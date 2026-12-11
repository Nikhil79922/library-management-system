package com.nikkssy.library_management.dto.bookLoan.request;

import com.nikkssy.library_management.entity.enums.BookCondition;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

@Schema(description = "Details recorded when a lost book turns up")
public record FoundBookRequest(

        @Schema(description = "Condition of the book. Defaults to GOOD when omitted.", example = "GOOD", defaultValue = "GOOD")
        BookCondition condition,

        @Schema(
                description = "Damage charge in INR. Required and must be greater than 0 when condition is DAMAGED. Not allowed when GOOD.",
                example = "200.00"
        )
        @DecimalMin(value = "0.01", message = "Damage charge must be greater than 0")
        @Digits(integer = 8, fraction = 2, message = "Damage charge must have at most 8 digits and 2 decimals")
        BigDecimal damageFine,

        @Schema(
                description = "Return what the member already paid towards the replacement charge. Any unpaid part is always waived.",
                example = "true",
                defaultValue = "false"
        )
        Boolean refundReplacement,

        @Schema(description = "Optional notes", example = "Found behind the returns shelf")
        @Size(max = 1000, message = "Notes cannot exceed 1000 characters")
        String notes
) {}
