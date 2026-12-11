package com.nikkssy.library_management.dto.fine.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

@Schema(description = "Return money a member paid for a fine")
public record RefundFineRequest(

        @Schema(description = "Amount to return, in INR. Leave out to return everything that was paid", example = "50.00")
        @DecimalMin(value = "0.01", message = "Amount must be greater than 0")
        @Digits(integer = 8, fraction = 2, message = "Amount must have at most 8 digits and 2 decimals")
        BigDecimal amount,

        @Schema(description = "Kept on the refund for audit. Only admins see it", example = "Charged twice by mistake")
        @NotBlank(message = "Reason is required")
        @Size(max = 500, message = "Reason cannot exceed 500 characters")
        String reason
) {}
