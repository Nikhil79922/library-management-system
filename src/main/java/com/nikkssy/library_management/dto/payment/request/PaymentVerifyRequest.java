package com.nikkssy.library_management.dto.payment.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * What the browser brings back from the gateway.
 * Razorpay returns all four. Stripe's return only carries the Checkout Session ID
 * (gatewayReferenceId), so gatewayPaymentId and verificationToken are optional here:
 * the Razorpay strategy requires them itself, and Stripe asks Stripe for the session.
 */
public record PaymentVerifyRequest(

        @NotBlank(message = "Transaction ID is required")
        @Size(max = 150)
        String transactionId,

        /* Razorpay only: required by RazorpayPaymentStrategy. */
        @Size(max = 150)
        String gatewayPaymentId,

        /* Razorpay only: the signature, required by RazorpayPaymentStrategy. */
        @Size(max = 1000)
        String verificationToken,

        @NotBlank(message = "Gateway reference ID is required")
        @Size(max = 150)
        String gatewayReferenceId

) {
}