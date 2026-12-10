package com.nikkssy.library_management.dto.bookLoan.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

@Schema(description = "Details for reporting a loaned book as lost")
public record MarkLostRequest(

        @Schema(
                description = "Replacement charge for the lost book (INR). Must be greater than 0.",
                example = "750.00"
        )
        @NotNull(message = "Replacement charge is required")
        @DecimalMin(value = "0.01", message = "Replacement charge must be greater than 0")
        @Digits(integer = 8, fraction = 2, message = "Replacement charge must have at most 8 digits and 2 decimals")
        BigDecimal replacementCharge,

        @Schema(
                description = "Optional notes about how or when the book was lost",
                example = "Member reported the book stolen on a train"
        )
        @Size(max = 1000, message = "Notes cannot exceed 1000 characters")
        String notes
) {}