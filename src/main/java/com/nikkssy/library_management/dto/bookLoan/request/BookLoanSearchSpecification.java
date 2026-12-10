
package com.nikkssy.library_management.dto.bookLoan.request;

import com.nikkssy.library_management.entity.enums.BookLoanStatus;
import com.nikkssy.library_management.entity.enums.BookLoanType;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public record BookLoanSearchSpecification(

        @Positive(message = "User ID must be positive")
        Long userId,

        @Positive(message = "Book ID must be positive")
        Long bookId,

        BookLoanStatus status,

        BookLoanType type,

        Instant checkoutDateFrom,

        Instant checkoutDateTo,

        Instant dueDateFrom,

        Instant dueDateTo,

        Boolean overdue,

        @Size(max = 100, message = "Search text cannot exceed 100 characters")
        String search
) {
}
