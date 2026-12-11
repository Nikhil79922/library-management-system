package com.nikkssy.library_management.dto.bookLoan.response;
import com.nikkssy.library_management.entity.enums.BookLoanStatus;
import com.nikkssy.library_management.entity.enums.BookLoanType;

import java.math.BigDecimal;
import java.time.Instant;

public record BookLoanResponse(

        Long id,

        Long userId,

        Long bookId,

        BookLoanType type,

        BookLoanStatus status,

        Instant checkoutDate,

        Instant dueDate,

        Instant actualReturnDate,

        Integer renewalCount,

        Integer maxRenewalCount,

        String notes,

        boolean overdue,

        long overdueDays,
        /** The late fine if the book came back now. 0.00 when it isn't overdue. */
        BigDecimal estimatedFine,

        Instant createdAt,

        Instant updatedAt

) {}
