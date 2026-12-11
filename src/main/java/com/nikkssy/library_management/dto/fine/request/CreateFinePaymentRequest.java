package com.nikkssy.library_management.dto.fine.request;

import com.nikkssy.library_management.entity.enums.PaymentGateways;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "Pay one or more pending fines online. Use either fineIds or payAllPending.")
public record CreateFinePaymentRequest(

        @Schema(description = "Gateway to pay with", example = "RAZORPAY")
        @NotNull(message = "Payment gateway is required")
        PaymentGateways paymentGateway,

        @Schema(description = "Fines to pay. Leave out when payAllPending is true", example = "[3, 4]")
        List<Long> fineIds,

        @Schema(description = "Pay every pending fine you have", example = "false")
        Boolean payAllPending,

        @Schema(
                description = "Pay only part of one fine, in INR. Leave out to pay everything owed. Only allowed with a single fine",
                example = "50.00"
        )
        @DecimalMin(value = "1.00", message = "Amount must be at least 1")
        @Digits(integer = 8, fraction = 2, message = "Amount must have at most 8 digits and 2 decimals")
        BigDecimal amount
) {}