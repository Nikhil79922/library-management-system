package com.nikkssy.library_management.dto.payment.response;

import com.nikkssy.library_management.entity.enums.PaymentStatus;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

public record PaymentVerificationResult(
        boolean verified,
        String gatewayPaymentId,
        String gatewayReferenceId,
        PaymentStatus paymentStatus,
        BigDecimal amount,
        String currency,

        @Schema(description = "How much of it is being sent back, because what it paid for was already settled", example = "0.00")
        BigDecimal refundedAmount
) {

    /** What a gateway reports, which knows nothing about refunds. */
    public PaymentVerificationResult(
            boolean verified,
            String gatewayPaymentId,
            String gatewayReferenceId,
            PaymentStatus paymentStatus,
            BigDecimal amount,
            String currency
    ) {
        this(verified, gatewayPaymentId, gatewayReferenceId, paymentStatus, amount, currency, BigDecimal.ZERO);
    }
}
