
package com.nikkssy.library_management.services.businessLogic.payment.strategy.stripe;

import com.nikkssy.library_management.dto.payment.request.PaymentVerifyRequest;
import com.nikkssy.library_management.dto.payment.response.PaymentLinkResponse;
import com.nikkssy.library_management.dto.payment.response.PaymentVerificationResult;
import com.nikkssy.library_management.entity.Payment;
import com.nikkssy.library_management.entity.enums.PaymentGateways;
import com.nikkssy.library_management.entity.enums.PaymentStatus;
import com.nikkssy.library_management.mapper.PaymentMapper;
import com.nikkssy.library_management.services.businessLogic.payment.strategy.PaymentStrategy;
import com.stripe.StripeClient;
import com.stripe.exception.StripeException;
import com.stripe.model.checkout.Session;
import com.stripe.param.checkout.SessionCreateParams;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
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

                            // Success redirect
                            .setSuccessUrl(
                                    frontendBaseUrl
                                            + "/payment-success/"
                                            + paymentId
                                            + "?session_id={CHECKOUT_SESSION_ID}"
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
}
