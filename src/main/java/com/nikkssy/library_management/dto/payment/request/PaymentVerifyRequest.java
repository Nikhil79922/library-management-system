package com.nikkssy.library_management.dto.payment.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PaymentVerifyRequest(

        @NotBlank(message = "Transaction ID is required")
        @Size(max = 150)
        String transactionId,

        @NotBlank(message = "Gateway payment ID is required")
        @Size(max = 150)
        String gatewayPaymentId,

        @NotBlank(message = "Verification token is required")
        @Size(max = 1000)
        String verificationToken,

        @NotBlank(message = "Gateway reference ID is required")
        @Size(max = 150)
        String gatewayReferenceId

) {
}