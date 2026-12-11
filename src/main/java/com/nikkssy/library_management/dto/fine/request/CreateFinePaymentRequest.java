package com.nikkssy.library_management.dto.fine.request;

import com.nikkssy.library_management.entity.enums.PaymentGateways;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.util.List;

@Schema(description = "Pay one or more pending fines online. Use either fineIds or payAllPending.")
public record CreateFinePaymentRequest(

        @Schema(description = "Gateway to pay with", example = "RAZORPAY")
        @NotNull(message = "Payment gateway is required")
        PaymentGateways paymentGateway,

        @Schema(description = "Fines to pay. Leave out when payAllPending is true", example = "[3, 4]")
        List<Long> fineIds,

        @Schema(description = "Pay every pending fine you have", example = "false")
        Boolean payAllPending
) {}