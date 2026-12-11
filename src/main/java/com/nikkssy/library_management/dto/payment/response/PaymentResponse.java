package com.nikkssy.library_management.dto.payment.response;

import com.nikkssy.library_management.entity.enums.PaymentGateways;
import com.nikkssy.library_management.entity.enums.PaymentStatus;
import com.nikkssy.library_management.entity.enums.PaymentType;

import java.math.BigDecimal;
import java.time.Instant;

public record PaymentResponse(

        Long id,

        Long userId,

        Long subscriptionId,

        PaymentType paymentType,

        PaymentGateways paymentGateway,

        PaymentStatus paymentStatus,

        BigDecimal amount,
        BigDecimal refundedAmount,

        String currency,

        String transactionId,

        String gatewayPaymentId,

        String description,

        String failureReason,

        Instant initiatedPaymentAt,

        Instant completedPaymentAt

) {
}
