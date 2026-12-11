package com.nikkssy.library_management.dto.fine.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;

import java.math.BigDecimal;

@Schema(description = "Money taken at the desk for a fine")
public record PayFineRequest(

        @Schema(description = "Amount taken, in INR. Leave out to pay everything still owed", example = "50.00")
        @DecimalMin(value = "0.01", message = "Amount must be greater than 0")
        @Digits(integer = 8, fraction = 2, message = "Amount must have at most 8 digits and 2 decimals")
        BigDecimal amount
) {}
