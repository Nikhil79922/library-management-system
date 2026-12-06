package com.nikkssy.library_management.dto.payment.response;

import com.nikkssy.library_management.entity.enums.PaymentGateways;
import com.nikkssy.library_management.entity.enums.PaymentStatus;

import java.math.BigDecimal;

public record PaymentOrderResponse(

        Long paymentId,

        String transactionId,

        PaymentGateways paymentGateway,

        PaymentStatus paymentStatus,

        BigDecimal amount,

        String currency,

        String paymentUrl,

        String gatewayReferenceId

) {
}

