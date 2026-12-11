package com.nikkssy.library_management.dto.payment;

import com.nikkssy.library_management.entity.enums.PaymentGateways;
import com.nikkssy.library_management.entity.enums.PaymentStatus;

/** A payment that should have finished by now, with what is needed to ask its gateway about it. */
public record StalePayment(Long id, PaymentGateways gateway, String gatewayPaymentLinkId, PaymentStatus status) {
}
