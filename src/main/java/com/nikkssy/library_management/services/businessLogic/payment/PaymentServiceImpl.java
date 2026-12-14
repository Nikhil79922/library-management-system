package com.nikkssy.library_management.services.businessLogic.payment;

import com.nikkssy.library_management.config.library.LibraryProperties;
import com.nikkssy.library_management.dto.users.UserResponse;
import com.nikkssy.library_management.dto.commonRes.PageResponse;
import com.nikkssy.library_management.dto.fine.request.CreateFinePaymentRequest;
import com.nikkssy.library_management.dto.payment.PaymentPage;
import com.nikkssy.library_management.dto.payment.StalePayment;
import com.nikkssy.library_management.dto.payment.request.CreatePaymentRequest;
import com.nikkssy.library_management.dto.payment.request.PaymentVerifyRequest;
import com.nikkssy.library_management.dto.payment.response.PaymentLinkResponse;
import com.nikkssy.library_management.dto.payment.response.PaymentOrderResponse;
import com.nikkssy.library_management.dto.payment.response.PaymentResponse;
import com.nikkssy.library_management.dto.payment.response.PaymentVerificationResult;
import com.nikkssy.library_management.entity.Fine;
import com.nikkssy.library_management.entity.Payment;
import com.nikkssy.library_management.entity.Subscription;
import com.nikkssy.library_management.entity.Users;
import com.nikkssy.library_management.entity.enums.PaymentGateways;
import com.nikkssy.library_management.entity.enums.PaymentStatus;
import com.nikkssy.library_management.entity.enums.PaymentType;
import com.nikkssy.library_management.exception.ForbiddenException;
import com.nikkssy.library_management.exception.NotFoundException;
import com.nikkssy.library_management.exception.ValidationException;
import com.nikkssy.library_management.mapper.PaymentMapper;
import com.nikkssy.library_management.repository.PaymentRepository;
import com.nikkssy.library_management.repository.SubscriptionRepository;
import com.nikkssy.library_management.repository.UserRepository;
import com.nikkssy.library_management.services.businessLogic.payment.resolver.PaymentStrategyResolver;
import com.nikkssy.library_management.services.businessLogic.payment.strategy.PaymentStrategy;
import com.nikkssy.library_management.services.impl.FineService;
import com.nikkssy.library_management.services.impl.PaymentService;
import com.nikkssy.library_management.services.impl.RefundService;
import com.nikkssy.library_management.services.impl.auth.AuthService;
import com.razorpay.RazorpayException;
import com.razorpay.Utils;
import com.stripe.StripeClient;
import com.stripe.exception.StripeException;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.model.checkout.Session;
import com.stripe.net.Webhook;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Objects;


@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentServiceImpl implements PaymentService {

    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final PaymentStrategyResolver paymentStrategyResolver;
    private final PaymentMapper paymentMapper;
    private final AuthService  authService;
    private final StripeClient stripeClient;
    private final FineService fineService;
    private final RefundService refundService;
    private final LibraryProperties properties;

    @Value("${razorpay.webhook.secret}")
    private String razorpayWebhookSecret;

    @Value("${stripe.webhook.secret}")
    private String stripeWebhookSecret;

    @Override
    @Transactional
    public PaymentOrderResponse createPaymentOrder(
            CreatePaymentRequest createPaymentRequest,
            Long subscriptionId
    ) {

        if (createPaymentRequest.paymentType() != PaymentType.MEMBERSHIP) {
            throw new ValidationException(
                    "Currently, only membership payments are supported"
            );
        }

        if (subscriptionId == null) {
            throw new ValidationException("Subscription ID is required");
        }

        Subscription subscription = subscriptionRepository.findById(subscriptionId)
                .orElseThrow(() -> new NotFoundException(
                        "Subscription not found with id: " + subscriptionId
                ));

        Users userDetails = userRepository.findById(subscription.getUser().getId())
                .orElseThrow(() -> new NotFoundException(
                        "User not found with id: " + subscription.getUser().getId()
                ));

        UserResponse currDetails = authService.getCurrentUser();

        if (!Objects.equals(subscription.getUser().getId(), currDetails.id())) {
            throw new ForbiddenException(
                    "You are not authorized to make payment for this subscription"
            );
        }

        if (!userDetails.getEnabled()) {
            throw new ForbiddenException(
                    "User is not active. Please contact the support team."
            );
        }

        if (subscription.isValid()) {
            throw new ValidationException("Subscription is already active");
        }

        // Neither could start, so the money would only be sent straight back
        if (subscription.getCancelledAt() != null) {
            throw new ValidationException("This subscription was cancelled. Please subscribe again");
        }

        if (subscriptionRepository.existsByUser_IdAndActiveTrue(currDetails.id())) {
            throw new ValidationException("You already have an active subscription");
        }

        PaymentStrategy paymentStrategy = paymentStrategyResolver.resolve(
                createPaymentRequest.paymentGateway()
        );

        Payment paymentDetails = paymentMapper.toEntity(
                createPaymentRequest,
                userDetails,
                subscription
        );

        Payment savedPayment = paymentRepository.save(paymentDetails);

        PaymentLinkResponse paymentLink =
                paymentStrategy.createPayment(savedPayment);

        return paymentMapper.toOrderResponse(savedPayment, paymentLink);
    }


    /**
     * Creates a gateway order for the member's pending fines.
     * The amount is what the fines in the database still owe. A member may ask to pay less than
     * that on a single fine, never more.
     * Fines are marked PAID later by handlePaymentStatus() once the payment is confirmed.
     */
    @Override
    @Transactional
    public PaymentOrderResponse createFinePaymentOrder(CreateFinePaymentRequest request) {

        UserResponse currentUser = authService.getCurrentUser();

        Users user = userRepository.findById(currentUser.id())
                .orElseThrow(() -> new NotFoundException(
                        "User not found with id: " + currentUser.id()
                ));

        if (!user.getEnabled()) {
            throw new ForbiddenException(
                    "User is not active. Please contact the support team."
            );
        }

        // Locks the fines and checks owner, status and in-flight payments
        List<Fine> fines = fineService.lockPayableFines(
                user.getId(),
                request.fineIds(),
                Boolean.TRUE.equals(request.payAllPending())
        );

        BigDecimal owed = fines.stream()
                .map(Fine::getOutstanding)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2);

        BigDecimal totalAmount = request.amount() == null
                ? owed
                : partPayment(request.amount().setScale(2), owed, fines.size());

        PaymentStrategy paymentStrategy = paymentStrategyResolver.resolve(
                request.paymentGateway()
        );

        Payment payment = paymentMapper.toFinePaymentEntity(
                request.paymentGateway(),
                user,
                totalAmount,
                fines
        );

        Payment savedPayment = paymentRepository.save(payment);

        fineService.attachPayment(fines, savedPayment);

        PaymentLinkResponse paymentLink =
                paymentStrategy.createPayment(savedPayment);

        return paymentMapper.toOrderResponse(savedPayment, paymentLink);
    }


    private BigDecimal partPayment(BigDecimal amount, BigDecimal owed, int fineCount) {

        if (fineCount != 1) {
            throw new ValidationException("Choose a single fine to pay only part of it");
        }

        BigDecimal remaining = owed.subtract(amount);

        if (remaining.signum() < 0) {
            throw new ValidationException("Only Rs " + owed.toPlainString() + " is owed on this fine");
        }

        // The gateways don't take less than Rs 1, so a smaller rest could never be paid online
        if (remaining.signum() > 0 && remaining.compareTo(BigDecimal.ONE) < 0) {
            throw new ValidationException("Leave at least Rs 1 to pay, or pay the whole fine");
        }

        return amount;
    }


    /**
     * Manual verification for every gateway (Razorpay, Stripe).
     * The gateway strategy verifies the payment with the provider, then the
     * shared handlePaymentStatus() applies the result, exactly as webhooks do.
     */
    @Override
    @Transactional
    public PaymentVerificationResult paymentVerify(PaymentVerifyRequest request) {

        Payment payment = paymentRepository
                .findByTransactionIdForUpdate(request.transactionId())
                .orElseThrow(() -> new NotFoundException(
                        "Payment not found for transaction ID: "
                                + request.transactionId()
                ));

        // The checkout session or payment link this payment was opened with. Checked before
        // anything is returned, so a transaction ID on its own tells nobody anything.
        if (!Objects.equals(payment.getGatewayPaymentLinkId(), request.gatewayReferenceId())) {
            throw new ValidationException("Invalid gateway reference ID");
        }

        // Razorpay sends its payment ID back; Stripe's return carries only the session ID.
        boolean gatewayPaymentIdGiven = request.gatewayPaymentId() != null
                && !request.gatewayPaymentId().isBlank();

        if (gatewayPaymentIdGiven
                && payment.getGatewayPaymentId() != null
                && !payment.getGatewayPaymentId().equals(request.gatewayPaymentId())) {
            throw new ValidationException("Invalid gateway payment ID");
        }

        if (payment.getPaymentStatus() == PaymentStatus.CONFIRMED) {
            return paymentMapper.toVerificationResult(payment);
        }

        PaymentStrategy strategy = paymentStrategyResolver.resolve(
                payment.getPaymentGateway()
        );

        PaymentVerificationResult result = strategy.verifyPayment(
                payment,
                request
        );

        if (!result.verified()
                || result.paymentStatus() != PaymentStatus.CONFIRMED) {
            throw new ValidationException("Payment verification failed");
        }

        handlePaymentStatus(
                payment,
                PaymentStatus.CONFIRMED,
                result.gatewayPaymentId(),
                result.amount(),
                result.currency(),
                null
        );

        if (payment.getPaymentStatus() != PaymentStatus.CONFIRMED) {
            throw new ValidationException(
                    "Payment cannot be confirmed. Current status: "
                            + payment.getPaymentStatus()
            );
        }

        return paymentMapper.toVerificationResult(payment);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<PaymentResponse> getAllPayments(Pageable pageable) {
        return getAllPayments(null, pageable);
    }

    /** Admin listing. Pass PaymentType.FINE to see only fine payments. */
    @Override
    @Transactional(readOnly = true)
    public PageResponse<PaymentResponse> getAllPayments(PaymentType paymentType, Pageable pageable) {

        Page<Payment> payments = (paymentType == null)
                ? paymentRepository.findAll(pageable)
                : paymentRepository.findByPaymentType(paymentType, pageable);

        return PageResponse.from(payments.map(paymentMapper::toResponse));
    }



    @Override
    @Transactional
    public void handleRazorpayWebhook(byte[] payload, String signature) {

        // 1. Preserve the original request body for signature verification
        String rawBody = new String(payload, StandardCharsets.UTF_8);

        try {
            if (signature == null || signature.isBlank()
                    || !Utils.verifyWebhookSignature(
                    rawBody,
                    signature,
                    razorpayWebhookSecret
            )) {

                throw new IllegalArgumentException(
                        "Invalid Razorpay webhook signature"
                );
            }

        } catch (RazorpayException exception) {

            log.error("Razorpay webhook signature verification failed", exception);

            throw new IllegalArgumentException(
                    "Unable to verify Razorpay webhook signature",
                    exception
            );
        }

        // 2. Parse the verified webhook payload
        JSONObject event = new JSONObject(rawBody);

        String eventType = event.getString("event");

        JSONObject eventPayload = event.getJSONObject("payload");

        log.info("Received Razorpay webhook event: {}", eventType);

        // 3. Process event according to its payload structure
        switch (eventType) {

            case "payment_link.paid" -> {

                JSONObject paymentLink = eventPayload
                        .getJSONObject("payment_link")
                        .getJSONObject("entity");

                JSONObject paymentEntity = eventPayload
                        .getJSONObject("payment")
                        .getJSONObject("entity");

                String linkId = paymentLink.getString("id");
                String referenceId = paymentLink.getString("reference_id");
                String linkStatus = paymentLink.getString("status");

                // Validate Payment Link status
                if (!"paid".equalsIgnoreCase(linkStatus)) {
                    throw new IllegalArgumentException(
                            "Razorpay Payment Link is not paid"
                    );
                }

                String gatewayPaymentId = paymentEntity.getString("id");
                String gatewayPaymentStatus = paymentEntity.getString("status");

                // Validate actual payment capture
                if (!"captured".equalsIgnoreCase(gatewayPaymentStatus)
                        || !paymentEntity.optBoolean("captured", false)) {

                    throw new IllegalArgumentException(
                            "Razorpay payment is not captured"
                    );
                }

                // Find and lock internal payment
                Payment payment = findPaymentByLinkId(linkId, referenceId);

                // Razorpay amount is in paise for INR
                long amountPaid = paymentEntity.getLong("amount");

                BigDecimal actualAmount = BigDecimal.valueOf(amountPaid)
                        .movePointLeft(2);

                String currency = paymentEntity.getString("currency");

                // Delegate to common payment status handler
                handlePaymentStatus(
                        payment,
                        PaymentStatus.CONFIRMED,
                        gatewayPaymentId,
                        actualAmount,
                        currency,
                        null
                );
            }

            case "payment_link.cancelled" -> {

                JSONObject paymentLink = eventPayload
                        .getJSONObject("payment_link")
                        .getJSONObject("entity");

                String linkId = paymentLink.getString("id");
                String referenceId = paymentLink.getString("reference_id");
                String linkStatus = paymentLink.getString("status");

                if (!"cancelled".equalsIgnoreCase(linkStatus)) {
                    throw new IllegalArgumentException(
                            "Razorpay Payment Link status mismatch"
                    );
                }

                Payment payment = findPaymentByLinkId(linkId, referenceId);

                handlePaymentStatus(
                        payment,
                        PaymentStatus.CANCELLED,
                        null,
                        null,
                        null,
                        "Razorpay Payment Link was cancelled"
                );
            }

            case "payment_link.expired" -> {

                JSONObject paymentLink = eventPayload
                        .getJSONObject("payment_link")
                        .getJSONObject("entity");

                String linkId = paymentLink.getString("id");
                String referenceId = paymentLink.getString("reference_id");
                String linkStatus = paymentLink.getString("status");

                if (!"expired".equalsIgnoreCase(linkStatus)) {
                    throw new IllegalArgumentException(
                            "Razorpay Payment Link status mismatch"
                    );
                }

                Payment payment = findPaymentByLinkId(linkId, referenceId);

                handlePaymentStatus(
                        payment,
                        PaymentStatus.EXPIRED,
                        null,
                        null,
                        null,
                        "Razorpay Payment Link expired"
                );
            }

            case "payment_link.partially_paid" -> {

                log.info(
                        "Ignoring partially paid Razorpay Payment Link. " +
                                "Partial payments are not supported. event={}",
                        eventType
                );
            }

            // These events have payload.payment.entity, not payment_link.entity.
            // The Payment Link events are the source of truth for this flow.
            case "payment.captured", "payment.failed" -> {

                log.info(
                        "Ignoring standalone Razorpay payment event: {}",
                        eventType
                );
            }

            default -> log.info(
                    "Ignoring unsupported Razorpay webhook event: {}",
                    eventType
            );
        }
    }




    @Override
    @Transactional
    public void handleStripeWebhook(byte[] payload, String signature) {

        // 1. Preserve the original request body
        String rawBody = new String(payload, StandardCharsets.UTF_8);

        // 2. Verify Stripe webhook signature
        try {

            if (signature == null || signature.isBlank()) {
                throw new IllegalArgumentException(
                        "Stripe webhook signature is missing"
                );
            }

            Webhook.constructEvent(
                    rawBody,
                    signature,
                    stripeWebhookSecret
            );

        } catch (SignatureVerificationException exception) {

            log.error("Stripe webhook signature verification failed");

            throw new IllegalArgumentException(
                    "Invalid Stripe webhook signature",
                    exception
            );
        }

        // 3. Parse the verified event
        JSONObject event = new JSONObject(rawBody);

        String eventType = event.getString("type");

        log.info("Received Stripe webhook event: {}", eventType);

        // 4. Process only supported Checkout Session events
        switch (eventType) {

            case "checkout.session.completed",
                 "checkout.session.async_payment_succeeded",
                 "checkout.session.async_payment_failed",
                 "checkout.session.expired" -> {

                JSONObject sessionObject = event
                        .getJSONObject("data")
                        .getJSONObject("object");

                String sessionId = sessionObject.getString("id");

                try {

                    // 5. Retrieve the latest Checkout Session from Stripe
                    Session session = stripeClient
                            .checkout()
                            .sessions()
                            .retrieve(sessionId);

                    // 6. Validate Checkout Session identity
                    if (!Objects.equals(session.getId(), sessionId)) {
                        throw new ValidationException(
                                "Stripe Checkout Session ID mismatch"
                        );
                    }

                    // 7. Find and lock internal payment
                    Payment payment = paymentRepository
                            .findByGatewayPaymentLinkIdForUpdate(sessionId)
                            .orElseThrow(() -> new NotFoundException(
                                    "Payment not found for Stripe Checkout Session: "
                                            + sessionId
                            ));

                    // 8. Validate payment gateway
                    if (payment.getPaymentGateway() != PaymentGateways.STRIPE) {
                        throw new ValidationException(
                                "Payment gateway mismatch"
                        );
                    }

                    // 9. Validate Checkout Session metadata
                    String metadataPaymentId = session.getMetadata() != null
                            ? session.getMetadata().get("paymentId")
                            : null;

                    String metadataTransactionId = session.getMetadata() != null
                            ? session.getMetadata().get("transactionId")
                            : null;

                    if (!Objects.equals(
                            metadataPaymentId,
                            String.valueOf(payment.getId())
                    )) {
                        throw new ValidationException(
                                "Stripe payment metadata mismatch"
                        );
                    }

                    if (!Objects.equals(
                            metadataTransactionId,
                            payment.getTransactionId()
                    )) {
                        throw new ValidationException(
                                "Stripe transaction reference mismatch"
                        );
                    }

                    // 10. Handle the event
                    switch (eventType) {

                        case "checkout.session.completed" -> {

                            if ("paid".equalsIgnoreCase(
                                    session.getPaymentStatus()
                            )) {

                                processStripeSuccessfulPayment(session, payment);

                            } else {

                                // Checkout completed, but delayed payment
                                // has not settled yet.
                                handlePaymentStatus(
                                        payment,
                                        PaymentStatus.PROCESSING,
                                        null,
                                        null,
                                        null,
                                        null
                                );

                                log.info(
                                        "Stripe Checkout completed; payment is still pending. sessionId={}",
                                        sessionId
                                );
                            }
                        }

                        case "checkout.session.async_payment_succeeded" -> {

                            processStripeSuccessfulPayment(session, payment);
                        }

                        case "checkout.session.async_payment_failed" -> {

                            handlePaymentStatus(
                                    payment,
                                    PaymentStatus.FAILED,
                                    null,
                                    null,
                                    null,
                                    "Stripe asynchronous payment failed"
                            );
                        }

                        case "checkout.session.expired" -> {

                            if (!"expired".equalsIgnoreCase(session.getStatus())) {
                                throw new ValidationException(
                                        "Stripe Checkout Session status mismatch"
                                );
                            }

                            handlePaymentStatus(
                                    payment,
                                    PaymentStatus.EXPIRED,
                                    null,
                                    null,
                                    null,
                                    "Stripe Checkout Session expired"
                            );
                        }

                        default -> log.info(
                                "Ignoring unsupported Stripe event: {}",
                                eventType
                        );
                    }

                } catch (StripeException exception) {

                    log.error(
                            "Stripe API failed while processing webhook. sessionId={}",
                            sessionId,
                            exception
                    );

                    throw new IllegalStateException(
                            "Unable to retrieve Stripe Checkout Session",
                            exception
                    );
                }
            }

            default -> log.info(
                    "Ignoring unsupported Stripe webhook event: {}",
                    eventType
            );
        }
    }


    /**
     * Confirms a paid Stripe Checkout Session through the shared handler.
     * Stripe amounts are in the smallest currency unit (cents/paise).
     */
    private void processStripeSuccessfulPayment(Session session, Payment payment) {

        if (!"paid".equalsIgnoreCase(session.getPaymentStatus())) {
            throw new ValidationException("Stripe Checkout Session is not paid");
        }

        if (session.getPaymentIntent() == null
                || session.getAmountTotal() == null
                || session.getCurrency() == null) {
            throw new ValidationException(
                    "Stripe Checkout Session is missing payment details"
            );
        }

        BigDecimal actualAmount = BigDecimal.valueOf(session.getAmountTotal())
                .movePointLeft(2);

        handlePaymentStatus(
                payment,
                PaymentStatus.CONFIRMED,
                session.getPaymentIntent(),
                actualAmount,
                session.getCurrency(),
                null
        );
    }


    /**
     * Common payment status handler.
     * Shared by manual verification and by the Razorpay and Stripe webhooks.
     * Handles both membership payments (activates the subscription)
     * and fine payments (marks the linked fines PAID).
     */

    private void handlePaymentStatus(
            Payment payment,
            PaymentStatus targetStatus,
            String gatewayPaymentId,
            BigDecimal actualAmount,
            String actualCurrency,
            String failureReason
    ) {

        // 1. Idempotency: payment is already confirmed
        if (payment.getPaymentStatus() == PaymentStatus.CONFIRMED) {

            if (targetStatus == PaymentStatus.CONFIRMED
                    && !Objects.equals(
                    gatewayPaymentId,
                    payment.getGatewayPaymentId()
            )) {

                throw new IllegalStateException(
                        "Payment already confirmed with a different gateway payment ID"
                );
            }

            log.info(
                    "Payment already confirmed. transactionId={}",
                    payment.getTransactionId()
            );

            return;
        }

        // 2. Only PENDING and PROCESSING payments can transition. The exception is money arriving for
        //    a payment we had already given up on: the member paid, so it has to be used or sent back
        boolean open = payment.getPaymentStatus() == PaymentStatus.PENDING
                || payment.getPaymentStatus() == PaymentStatus.PROCESSING;

        if (!open && targetStatus != PaymentStatus.CONFIRMED) {

            log.info(
                    "Ignoring payment status update. transactionId={}, currentStatus={}, requestedStatus={}",
                    payment.getTransactionId(),
                    payment.getPaymentStatus(),
                    targetStatus
            );

            return;
        }

        // 3. Validate successful payment details
        if (targetStatus == PaymentStatus.CONFIRMED) {

            if (gatewayPaymentId == null
                    || actualAmount == null
                    || actualCurrency == null) {

                throw new ValidationException(
                        "Verified payment details are required"
                );
            }

            if (payment.getGatewayPaymentId() != null
                    && !payment.getGatewayPaymentId().equals(gatewayPaymentId)) {

                throw new IllegalStateException(
                        "Payment is already associated with another gateway payment ID"
                );
            }

            if (actualAmount.compareTo(payment.getAmount()) != 0) {
                throw new ValidationException(
                        "Payment amount mismatch"
                );
            }

            if (!payment.getCurrency().equalsIgnoreCase(actualCurrency)) {
                throw new ValidationException(
                        "Payment currency mismatch"
                );
            }

            if (!open) {
                log.warn(
                        "Payment confirmed after it was {}. transactionId={}",
                        payment.getPaymentStatus(),
                        payment.getTransactionId()
                );
            }

            // 4. Update gateway payment details
            payment.setGatewayPaymentId(gatewayPaymentId);
            payment.setCompletedPaymentAt(Instant.now());

            // 5. Activate associated subscription (membership payments only)
            if (payment.getSubscription() != null) {
                activateOrRefund(payment);
            }

            // 5b. Settle the fines covered by this payment (fine payments only)
            if (payment.getPaymentType() == PaymentType.FINE) {

                BigDecimal leftOver = fineService.settleFinesForPayment(payment);

                if (leftOver.signum() > 0) {
                    refundService.refundPayment(payment, leftOver, "Fine was already settled");
                }
            }
        }

        // 6. Update payment status and failure reason
        payment.setPaymentStatus(targetStatus);
        payment.setFailureReason(failureReason);

        // Keep the subscription's status in sync so the user is not blocked from retrying
        if (targetStatus != PaymentStatus.CONFIRMED && payment.getSubscription() != null) {
            syncSubscription(payment.getSubscription().getId(), targetStatus);
        }

        log.info(
                "Payment status updated successfully. transactionId={}, status={}, gateway={}",
                payment.getTransactionId(),
                targetStatus,
                payment.getPaymentGateway()
        );
    }

    /** A subscription that another payment has already paid for keeps its status, whatever becomes of this one. */
    private void syncSubscription(Long subscriptionId, PaymentStatus status) {

        Subscription subscription = subscriptionRepository.findByIdForUpdate(subscriptionId).orElseThrow();

        if (!subscription.isActive() && subscription.getPaymentStatus() != PaymentStatus.CONFIRMED) {
            subscription.setPaymentStatus(status);
        }
    }

    /** A member can have one active membership, so money for one that can't start is sent back. */
    private void activateOrRefund(Payment payment) {

        // Locked, because another payment for the same subscription may be confirming right now
        Subscription subscription = subscriptionRepository
                .findByIdForUpdate(payment.getSubscription().getId())
                .orElseThrow();

        boolean canStart = !subscription.isActive()
                && subscription.getCancelledAt() == null
                && !subscriptionRepository.existsByUser_IdAndActiveTrue(payment.getUser().getId());

        if (canStart) {
            subscription.setPaymentStatus(PaymentStatus.CONFIRMED);
            subscription.activate();
            return;
        }

        refundService.refundPayment(payment, payment.getAmount(),
                subscription.isActive() ? "Membership was already paid for" : "Membership could not be started");

        // Left in progress it would stop the member from subscribing again
        if (subscription.getPaymentStatus() == PaymentStatus.PENDING
                || subscription.getPaymentStatus() == PaymentStatus.PROCESSING) {
            subscription.setPaymentStatus(PaymentStatus.CANCELLED);
        }
    }


    private static final String STALE_REASON = "Payment was not completed in time";

    /** A PROCESSING payment is one the member did complete but the bank hasn't settled yet, so it gets longer. */
    @Override
    @Transactional(readOnly = true)
    public List<StalePayment> findStalePayments(Long afterId, int limit) {

        Instant now = Instant.now();

        return paymentRepository.findStale(
                afterId,
                now.minus(properties.payments().pendingTimeout()),
                now.minus(properties.payments().processingTimeout()),
                Limit.of(limit)
        );
    }

    @Override
    @Transactional
    public void confirmStalePayment(Long paymentId, PaymentPage page) {

        handlePaymentStatus(
                paymentRepository.findByIdForUpdate(paymentId).orElseThrow(),
                PaymentStatus.CONFIRMED,
                page.gatewayPaymentId(),
                page.amount(),
                page.currency(),
                null
        );
    }

    @Override
    @Transactional
    public void markPaymentProcessing(Long paymentId) {

        handlePaymentStatus(
                paymentRepository.findByIdForUpdate(paymentId).orElseThrow(),
                PaymentStatus.PROCESSING,
                null,
                null,
                null,
                null
        );
    }

    /** Releases the fines or the membership the payment was holding. */
    @Override
    @Transactional
    public boolean cancelStalePayment(Long paymentId, PaymentStatus status) {

        List<Long> ids = List.of(paymentId);

        if (paymentRepository.cancelStalePayments(ids, status, PaymentStatus.CANCELLED, STALE_REASON) == 0) {
            return false;
        }

        subscriptionRepository.syncCancelledSubscriptions(ids, status, PaymentStatus.CANCELLED);
        return true;
    }

    @Override
    @Transactional
    public int cancelAbandonedSubscriptions() {

        Instant now = Instant.now();

        return subscriptionRepository.cancelAbandoned(now.minus(properties.payments().pendingTimeout()), now);
    }


    private Payment findPaymentByLinkId(
            String linkId,
            String referenceId
    ) {

        Payment payment = paymentRepository
                .findByGatewayPaymentLinkIdForUpdate(linkId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Payment not found for Razorpay Payment Link: " + linkId
                ));

        if (!Objects.equals(
                payment.getTransactionId(),
                referenceId
        )) {
            throw new IllegalArgumentException(
                    "Payment transaction reference mismatch"
            );
        }

        return payment;
    }

}