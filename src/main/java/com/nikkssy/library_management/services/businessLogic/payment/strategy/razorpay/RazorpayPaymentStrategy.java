
package com.nikkssy.library_management.services.businessLogic.payment.strategy.razorpay;

import com.nikkssy.library_management.dto.payment.request.PaymentVerifyRequest;
import com.nikkssy.library_management.dto.payment.response.PaymentLinkResponse;
import com.nikkssy.library_management.dto.payment.response.PaymentVerificationResult;
import com.nikkssy.library_management.entity.Payment;
import com.nikkssy.library_management.entity.enums.PaymentGateways;
import com.nikkssy.library_management.entity.enums.PaymentStatus;
import com.nikkssy.library_management.exception.ValidationException;
import com.nikkssy.library_management.mapper.PaymentMapper;
import com.nikkssy.library_management.services.businessLogic.payment.strategy.PaymentStrategy;
import com.razorpay.PaymentLink;
import com.razorpay.RazorpayClient;
import com.razorpay.RazorpayException;
import com.razorpay.Utils;
import lombok.extern.slf4j.Slf4j;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Service
@Slf4j
public class RazorpayPaymentStrategy implements PaymentStrategy {

    private final PaymentMapper paymentMapper;
    private final RazorpayClient razorpayClient;
    private final String frontendBaseUrl;
    private final String razorpayKeySecret;

    public RazorpayPaymentStrategy(
            PaymentMapper paymentMapper,
            RazorpayClient razorpayClient,
            @Value("${app.frontend.base-url}") String frontendBaseUrl,
            @Value("${razorpay.api.secret}")  String razorpayKeySecret
    ) {
        this.paymentMapper = paymentMapper;
        this.razorpayClient = razorpayClient;
        this.frontendBaseUrl = frontendBaseUrl;
        this.razorpayKeySecret = razorpayKeySecret;
    }

    @Override
    public PaymentGateways getPaymentMethod() {
        return PaymentGateways.RAZORPAY;
    }

    @Override
    public PaymentLinkResponse createPayment(Payment payment) {

        log.info(
                "Creating Razorpay payment link for transactionId={}",
                payment.getTransactionId()
        );

        PaymentLink razorpayPaymentLink =
                createRazorpayLink(payment);

        payment.setGatewayPaymentLinkId(
                razorpayPaymentLink.get("id")
        );

        PaymentLinkResponse response =
                paymentMapper.toLinkRazorPayResponse(
                        razorpayPaymentLink
                );

        log.info(
                "Razorpay payment link created for transactionId={}",
                payment.getTransactionId()
        );

        return response;
    }



    @Override
    public PaymentVerificationResult verifyPayment(
            Payment payment,
            PaymentVerifyRequest request
    ) {
        try {
            // 1. Validate internal references
            if (!payment.getGatewayPaymentLinkId()
                    .equals(request.gatewayReferenceId())) {
                throw new ValidationException("Invalid payment link ID");
            }

            if (!payment.getTransactionId()
                    .equals(request.transactionId())) {
                throw new ValidationException("Invalid transaction reference");
            }

            // 2. Fetch Payment Link from Razorpay
            PaymentLink paymentLink =
                    razorpayClient.paymentLink.fetch(
                            request.gatewayReferenceId()
                    );

            String actualStatus = paymentLink.get("status");

            // 3. Verify signature using actual gateway status
            JSONObject options = new JSONObject();

            options.put("payment_link_id", request.gatewayReferenceId());
            options.put("razorpay_payment_id", request.gatewayPaymentId());
            options.put("payment_link_reference_id", payment.getTransactionId());
            options.put("payment_link_status", actualStatus);
            options.put("razorpay_signature", request.verificationToken());

            boolean signatureVerified = Utils.verifyPaymentLink(
                    options,
                    razorpayKeySecret
            );

            if (!signatureVerified) {
                throw new ValidationException(
                        "Invalid Razorpay payment signature"
                );
            }

            // 4. Extract actual gateway values
            long amountPaid = ((Number) paymentLink.get("amount_paid")).longValue();

            BigDecimal actualAmount = BigDecimal.valueOf(amountPaid)
                    .movePointLeft(2);

            String actualCurrency = paymentLink.get("currency");

            // 5. Validate amount and currency
            if (actualAmount.compareTo(payment.getAmount()) != 0) {
                throw new ValidationException("Payment amount mismatch");
            }

            if (!actualCurrency.equalsIgnoreCase(payment.getCurrency())) {
                throw new ValidationException("Payment currency mismatch");
            }

            // 6. Return verification result
            boolean paid = "paid".equalsIgnoreCase(actualStatus);

            return new PaymentVerificationResult(
                    paid,
                    request.gatewayPaymentId(),
                    request.gatewayReferenceId(),
                    paid ? PaymentStatus.CONFIRMED : PaymentStatus.PENDING,
                    actualAmount,
                    actualCurrency
            );

        } catch (RazorpayException exception) {
            log.error(
                    "Razorpay verification failed for transactionId={}",
                    payment.getTransactionId(),
                    exception
            );

            throw new IllegalStateException(
                    "Unable to verify Razorpay payment",
                    exception
            );
        }
    }

    private PaymentLink createRazorpayLink(Payment payment) {

        // This conversion assumes INR (1 INR = 100 paise).
        long amountInPaise = payment.getAmount()
                .movePointRight(2)
                .setScale(0, RoundingMode.UNNECESSARY)
                .longValueExact();

        JSONObject customer = new JSONObject();

        customer.put("name", payment.getUser().getFullName());
        customer.put("email", payment.getUser().getEmail());
        String contact = payment.getUser().getCountryCode()
                + payment.getUser().getPhone();
        customer.put("contact", contact);



        JSONObject request = new JSONObject();

        request.put("customer", customer);

        request.put("amount", amountInPaise);
        request.put("currency", payment.getCurrency());

        request.put(
                "description",
                "Payment for transaction " + payment.getTransactionId()
        );

        request.put(
                "reference_id",
                payment.getTransactionId()
        );

        JSONObject notify = new JSONObject();
        notify.put("email", true);
        notify.put("sms", true);

        request.put("notify", notify);
        request.put("reminder_enable", true);

        request.put(
                "callback_url",
                frontendBaseUrl + "/payment/callback"
        );

        request.put("callback_method", "get");

        try {
            return razorpayClient.paymentLink.create(request);

        } catch (RazorpayException exception) {

            log.error(
                    "Failed to create Razorpay payment link for transactionId={}",
                    payment.getTransactionId(),
                    exception
            );

            throw new IllegalStateException(
                    "Unable to create Razorpay payment link",
                    exception
            );
        }
    }
}
