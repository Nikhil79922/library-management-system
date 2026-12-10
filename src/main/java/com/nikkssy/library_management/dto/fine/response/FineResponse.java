package com.nikkssy.library_management.dto.fine.response;

import com.nikkssy.library_management.entity.enums.FineStatus;
import com.nikkssy.library_management.entity.enums.FineType;

import java.math.BigDecimal;
import java.time.Instant;

public record FineResponse(
        Long id,
        Long userId,
        Long bookLoanId,
        String bookTitle,
        FineType type,
        BigDecimal amount,
        FineStatus status,
        String reason,
        Instant settledDate,
        Instant createdAt      // drop if BaseEntity has no getCreatedAt()
) {}
