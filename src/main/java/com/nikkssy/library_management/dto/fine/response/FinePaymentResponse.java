package com.nikkssy.library_management.dto.fine.response;

import com.nikkssy.library_management.entity.enums.FineSettlementSource;
import com.nikkssy.library_management.entity.enums.PaymentGateways;
import com.nikkssy.library_management.entity.enums.PaymentStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;

@Schema(description = "One payment, or attempt to pay, towards a fine")
public record FinePaymentResponse(

        Long id,

        @Schema(description = "Online payment id. Null for money taken at the desk", example = "88")
        Long paymentId,

        @Schema(example = "ONLINE_PAYMENT")
        FineSettlementSource source,

        @Schema(description = "Null for money taken at the desk", example = "RAZORPAY")
        PaymentGateways paymentGateway,

        @Schema(description = "CONFIRMED for money taken at the desk", example = "CONFIRMED")
        PaymentStatus paymentStatus,

        @Schema(description = "Amount meant for this fine, in INR", example = "50.00")
        BigDecimal amount,

        @Schema(description = "Amount that paid off the fine: 0 until the payment is confirmed", example = "50.00")
        BigDecimal appliedAmount,

        @Schema(description = "Amount sent back", example = "0.00")
        BigDecimal refundedAmount,

        String transactionId,

        Instant createdAt
) {}
