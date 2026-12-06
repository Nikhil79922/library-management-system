package com.nikkssy.library_management.dto.payment.request;

import com.nikkssy.library_management.entity.enums.PaymentGateways;
import com.nikkssy.library_management.entity.enums.PaymentType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreatePaymentRequest(

        @NotNull(message = "Payment type is required")
        PaymentType paymentType,

        @NotNull(message = "Payment gateway is required")
        PaymentGateways paymentGateway,

        @Size(max = 500, message = "Description cannot exceed 500 characters")
        String description

) {
}

