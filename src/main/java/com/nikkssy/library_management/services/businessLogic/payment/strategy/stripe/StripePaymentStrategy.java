
package com.nikkssy.library_management.services.businessLogic.payment.strategy.stripe;

import com.nikkssy.library_management.dto.payment.GatewayRefund;
import com.nikkssy.library_management.dto.payment.PaymentPage;
import com.nikkssy.library_management.dto.payment.RefundCommand;
import com.nikkssy.library_management.dto.payment.request.PaymentVerifyRequest;
import com.nikkssy.library_management.dto.payment.response.PaymentLinkResponse;
import com.nikkssy.library_management.dto.payment.response.PaymentVerificationResult;
import com.nikkssy.library_management.entity.Payment;
import com.nikkssy.library_management.entity.enums.PaymentGateways;
import com.nikkssy.library_management.entity.enums.PaymentStatus;
import com.nikkssy.library_management.mapper.PaymentMapper;
import com.nikkssy.library_management.services.businessLogic.payment.strategy.PaymentStrategy;
import com.stripe.StripeClient;
import com.stripe.exception.InvalidRequestException;
import com.stripe.exception.StripeException;
import com.stripe.model.Refund;
import com.stripe.model.checkout.Session;
import com.stripe.param.RefundCreateParams;
import com.stripe.param.RefundListParams;
import com.stripe.param.checkout.SessionCreateParams;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

@Service
@RequiredArgsConstructor
@Slf4j
public class StripePaymentStrategy implements PaymentStrategy {

    private final PaymentMapper paymentMapper;
    private final StripeClient stripeClient;

    @Value("${app.frontend.base-url}")
    private String frontendBaseUrl;

    @Override
    public PaymentGateways getPaymentMethod() {
        return PaymentGateways.STRIPE;
    }

    // ---------------------------------------------------------
    // 1. CREATE PAYMENT
    // ---------------------------------------------------------

    @Override
    public PaymentLinkResponse createPayment(Payment payment) {

        log.info(
                "Creating Stripe Checkout Session for paymentId={}",
                payment.getId()
        );

        Session stripeSession = createStripeLink(payment);

        // Store the Checkout Session ID.
        // This is not the actual PaymentIntent ID.
        payment.setGatewayPaymentLinkId(stripeSession.getId());

        log.info(
                "Stripe Checkout Session created successfully. paymentId={}, sessionId={}",
                payment.getId(),
                stripeSession.getId()
        );

        return paymentMapper.toStripePaymentLinkResponse(stripeSession);
    }

    // ---------------------------------------------------------
    // 2. CREATE STRIPE CHECKOUT SESSION
    // ---------------------------------------------------------

    private Session createStripeLink(Payment payment) {

        try {

            BigDecimal amount = payment.getAmount();

            long stripeAmount = amount
                    .movePointRight(2)
                    .setScale(0, RoundingMode.UNNECESSARY)
                    .longValueExact();

            String paymentId = String.valueOf(payment.getId());

            SessionCreateParams.PaymentIntentData paymentIntentData =
                    SessionCreateParams.PaymentIntentData.builder()
                            .putMetadata("paymentId", paymentId)
                            .putMetadata(
                                    "transactionId",
                                    payment.getTransactionId()
                            )
                            .build();

            SessionCreateParams params =
                    SessionCreateParams.builder()

                            // Payment method
                            .addPaymentMethodType(
                                    SessionCreateParams.PaymentMethodType.CARD
                            )

                            // One-time payment
                            .setMode(
                                    SessionCreateParams.Mode.PAYMENT
                            )

                            // Success redirect. It carries what POST /payments/verify needs
                            // (session and transaction IDs), so the page confirms the payment
                            // straight away instead of waiting for the webhook or the cron.
                            .setSuccessUrl(
                                    frontendBaseUrl
                                            + "/payment-success/"
                                            + paymentId
                                            + "?session_id={CHECKOUT_SESSION_ID}"
                                            + "&transaction_id="
                                            + URLEncoder.encode(
                                                    payment.getTransactionId(),
                                                    StandardCharsets.UTF_8
                                            )
                            )

                            // Cancel redirect
                            .setCancelUrl(
                                    frontendBaseUrl + "/payment/cancel"
                            )

                            // Checkout Session metadata
                            .putMetadata("paymentId", paymentId)
                            .putMetadata(
                                    "transactionId",
                                    payment.getTransactionId()
                            )

                            // PaymentIntent metadata
                            .setPaymentIntentData(paymentIntentData)

                            // Product / amount
                            .addLineItem(
                                    SessionCreateParams.LineItem.builder()
                                            .setQuantity(1L)
                                            .setPriceData(
                                                    SessionCreateParams.LineItem
                                                            .PriceData.builder()
                                                            .setCurrency(
                                                                    payment.getCurrency()
                                                                            .toLowerCase()
                                                            )
                                                            .setUnitAmount(stripeAmount)
                                                            .setProductData(
                                                                    SessionCreateParams
                                                                            .LineItem
                                                                            .PriceData
                                                                            .ProductData
                                                                            .builder()
                                                                            .setName(
                                                                                    payment.getDescription() != null
                                                                                            ? payment.getDescription()
                                                                                            : "Payment #" + paymentId
                                                                            )
                                                                            .build()
                                                            )
                                                            .build()
                                            )
                                            .build()
                            )
                            .build();

            return stripeClient
                    .checkout()
                    .sessions()
                    .create(params);

        } catch (StripeException exception) {

            log.error(
                    "Stripe API failed while creating Checkout Session. paymentId={}",
                    payment.getId(),
                    exception
            );

            throw new IllegalStateException(
                    "Failed to create Stripe Checkout Session",
                    exception
            );

        } catch (ArithmeticException exception) {

            log.error(
                    "Invalid Stripe payment amount. paymentId={}",
                    payment.getId(),
                    exception
            );

            throw new IllegalArgumentException(
                    "Payment amount has invalid precision or is out of range",
                    exception
            );
        }
    }

    // ---------------------------------------------------------
    // 3. VERIFY PAYMENT
    // ---------------------------------------------------------

    @Override
    public PaymentVerificationResult verifyPayment(
            Payment payment,
            PaymentVerifyRequest request
    ) {

        try {
            // Validate internal transaction reference
            if (!Objects.equals(
                    payment.getTransactionId(),
                    request.transactionId()
            )) {
                throw new IllegalArgumentException(
                        "Invalid transaction reference"
                );
            }

            // Validate Checkout Session ID
            if (!Objects.equals(
                    payment.getGatewayPaymentLinkId(),
                    request.gatewayReferenceId()
            )) {
                throw new IllegalArgumentException(
                        "Invalid Stripe Checkout Session ID"
                );
            }

            // Retrieve the authoritative Checkout Session
            Session session = stripeClient
                    .checkout()
                    .sessions()
                    .retrieve(request.gatewayReferenceId());

            // Validate session identity
            if (!Objects.equals(
                    session.getId(),
                    payment.getGatewayPaymentLinkId()
            )) {
                throw new IllegalArgumentException(
                        "Stripe Checkout Session mismatch"
                );
            }

            // Validate internal payment metadata
            String metadataPaymentId = session.getMetadata() != null
                    ? session.getMetadata().get("paymentId")
                    : null;

            if (!Objects.equals(
                    metadataPaymentId,
                    String.valueOf(payment.getId())
            )) {
                throw new IllegalArgumentException(
                        "Stripe payment metadata mismatch"
                );
            }

            String metadataTransactionId = session.getMetadata() != null
                    ? session.getMetadata().get("transactionId")
                    : null;

            if (!Objects.equals(
                    metadataTransactionId,
                    payment.getTransactionId()
            )) {
                throw new IllegalArgumentException(
                        "Stripe transaction metadata mismatch"
                );
            }

            // Retrieve actual PaymentIntent ID
            String paymentIntentId = session.getPaymentIntent();

            if (paymentIntentId == null || paymentIntentId.isBlank()) {
                throw new IllegalArgumentException(
                        "Stripe PaymentIntent ID is missing"
                );
            }

            // Validate PaymentIntent ID if supplied
            if (request.gatewayPaymentId() != null
                    && !request.gatewayPaymentId().isBlank()
                    && !Objects.equals(
                    paymentIntentId,
                    request.gatewayPaymentId()
            )) {
                throw new IllegalArgumentException(
                        "Stripe PaymentIntent ID mismatch"
                );
            }

            // Validate amount
            Long amountTotal = session.getAmountTotal();

            if (amountTotal == null) {
                throw new IllegalArgumentException(
                        "Stripe payment amount is missing"
                );
            }

            BigDecimal actualAmount = BigDecimal
                    .valueOf(amountTotal)
                    .movePointLeft(2);

            // Validate currency
            String actualCurrency = session.getCurrency();

            if (actualCurrency == null || actualCurrency.isBlank()) {
                throw new IllegalArgumentException(
                        "Stripe payment currency is missing"
                );
            }

            // Determine payment status
            boolean paid = "paid".equalsIgnoreCase(
                    session.getPaymentStatus()
            );

            return new PaymentVerificationResult(
                    paid,
                    paymentIntentId,
                    session.getId(),
                    paid
                            ? PaymentStatus.CONFIRMED
                            : PaymentStatus.PENDING,
                    actualAmount,
                    actualCurrency
            );

        } catch (StripeException exception) {

            log.error(
                    "Stripe verification failed. transactionId={}",
                    payment.getTransactionId(),
                    exception
            );

            throw new IllegalStateException(
                    "Unable to verify Stripe payment",
                    exception
            );
        }
    }

    // ---------------------------------------------------------
    // 4. REFUND
    // ---------------------------------------------------------

    @Override
    public GatewayRefund refund(RefundCommand command) {

        String refundId = String.valueOf(command.refundId());

        try {
            RefundListParams existing = RefundListParams.builder()
                    .setPaymentIntent(command.gatewayPaymentId())
                    .setLimit(100L)
                    .build();

            for (Refund refund : stripeClient.refunds().list(existing).getData()) {
                if (refund.getMetadata() != null
                        && refundId.equals(refund.getMetadata().get("refundId"))
                        && !isFailed(refund)) {
                    return toGatewayRefund(refund);
                }
            }

            return toGatewayRefund(stripeClient.refunds().create(RefundCreateParams.builder()
                    .setPaymentIntent(command.gatewayPaymentId())
                    .setAmount(command.amount()
                            .movePointRight(2)
                            .setScale(0, RoundingMode.UNNECESSARY)
                            .longValueExact())
                    .putMetadata("refundId", refundId)
                    .build()));

        } catch (StripeException exception) {
            throw new IllegalStateException("Stripe refund failed", exception);
        }
    }

    @Override
    public GatewayRefund checkRefund(String gatewayRefundId) {
        try {
            return toGatewayRefund(stripeClient.refunds().retrieve(gatewayRefundId));

        } catch (StripeException exception) {
            throw new IllegalStateException("Unable to check Stripe refund", exception);
        }
    }

    private GatewayRefund toGatewayRefund(Refund refund) {

        if (isFailed(refund)) {
            String why = refund.getFailureReason() != null ? refund.getFailureReason() : refund.getStatus();
            return GatewayRefund.failed(refund.getId(), "Stripe refund " + refund.getId() + ": " + why);
        }

        return "succeeded".equals(refund.getStatus())
                ? GatewayRefund.done(refund.getId())
                : GatewayRefund.onItsWay(refund.getId());
    }

    private boolean isFailed(Refund refund) {
        return "failed".equals(refund.getStatus()) || "canceled".equals(refund.getStatus());
    }

    // ---------------------------------------------------------
    // 5. LOOK UP AND CLOSE THE PAYMENT PAGE
    // ---------------------------------------------------------

    @Override
    public PaymentPage lookUp(String paymentLinkId) {
        try {
            Session session = stripeClient.checkout().sessions().retrieve(paymentLinkId);

            if ("paid".equals(session.getPaymentStatus())) {
                return PaymentPage.paid(
                        session.getPaymentIntent(),
                        BigDecimal.valueOf(session.getAmountTotal()).movePointLeft(2),
                        session.getCurrency()
                );
            }

            return PaymentPage.of(switch (session.getStatus()) {
                case "complete" -> PaymentPage.State.SETTLING;
                case "expired" -> PaymentPage.State.CLOSED;
                default -> PaymentPage.State.OPEN;
            });

        } catch (InvalidRequestException exception) {

            // For example a session made with the test keys, looked up with the live ones
            if ("resource_missing".equals(exception.getCode())) {
                return PaymentPage.of(PaymentPage.State.CLOSED);
            }

            throw new IllegalStateException("Unable to look up Stripe Checkout Session", exception);

        } catch (StripeException exception) {
            throw new IllegalStateException("Unable to look up Stripe Checkout Session", exception);
        }
    }

    @Override
    public void closePayment(String paymentLinkId) {
        try {
            stripeClient.checkout().sessions().expire(paymentLinkId);

        } catch (StripeException exception) {
            throw new IllegalStateException("Unable to expire Stripe Checkout Session", exception);
        }
    }
}
