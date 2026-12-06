package com.nikkssy.library_management.dto.payment.response;

import com.nikkssy.library_management.entity.enums.PaymentStatus;

import java.math.BigDecimal;

public record PaymentVerificationResult(
        boolean verified,
        String gatewayPaymentId,
        String gatewayReferenceId,
        PaymentStatus paymentStatus,
        BigDecimal amount,
        String currency
) {}