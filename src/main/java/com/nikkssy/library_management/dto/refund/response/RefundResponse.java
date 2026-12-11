package com.nikkssy.library_management.dto.refund.response;

import com.nikkssy.library_management.entity.enums.PaymentGateways;
import com.nikkssy.library_management.entity.enums.RefundMethod;
import com.nikkssy.library_management.entity.enums.RefundStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;

@Schema(description = "Money sent back to a member")
public record RefundResponse(

        Long id,
        Long userId,

        @Schema(description = "Online payment the money came from. Null for a desk refund")
        Long paymentId,

        @Schema(description = "Fine it was paid for. Null when a whole payment is returned")
        Long fineId,

        BigDecimal amount,
        String currency,
        RefundMethod method,
        RefundStatus status,
        PaymentGateways paymentGateway,

        @Schema(description = "Only admins see this")
        String reason,

        @Schema(description = "Why the gateway refused it. Only admins see this")
        String failureReason,

        String gatewayRefundId,
        Instant createdAt,
        Instant completedAt
) {}
