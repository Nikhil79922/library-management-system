package com.nikkssy.library_management.dto.bookLoan.request;

import com.nikkssy.library_management.entity.enums.BookLoanType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;

public record CreateBookLoanRequest(

        @NotNull(message = "Book ID is required")
        @Positive(message = "Book ID must be positive")
        Long bookId,

        @Schema(description = "Ignored: a new loan is always a CHECKOUT", deprecated = true)
        BookLoanType type,

        @NotNull(message = "Requested duration is required")
        @Min(value = 5, message = "Minimum loan duration is 5 days")
        @Max(value = 50, message = "Maximum loan duration is 50 days")
        Integer requestedDurationDays,

        @Size(max = 1000, message = "Notes cannot exceed 1000 characters")
        String notes

) {}