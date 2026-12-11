package com.nikkssy.library_management.dto.payment;

import java.math.BigDecimal;

/** What a gateway needs to send money back. refundId makes the call safe to repeat. */
public record RefundCommand(Long refundId, String gatewayPaymentId, BigDecimal amount) {
}
