package com.nikkssy.library_management.dto.bookLoan.response;
import com.nikkssy.library_management.entity.enums.BookLoanStatus;
import com.nikkssy.library_management.entity.enums.BookLoanType;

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

        Instant createdAt,

        Instant updatedAt

) {}
