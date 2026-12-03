
package com.nikkssy.library_management.dto.Subscriptions.response;

import com.nikkssy.library_management.entity.enums.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record SubscriptionResponse(

        Long id,

        Long userId,
        Long planId,

        String planName,
        String planCode,

        Integer durationDays,

        BigDecimal price,
        String currency,

        PaymentStatus paymentStatus,

        Integer maxBooksAllowed,
        Integer maxDaysPerBook,

        boolean active,
        boolean autoRenew,
        boolean valid,
        boolean expired,

        Instant startTime,
        Instant endTime,
        Instant cancelledAt,

        Long daysRemaining,

        String cancellationReason,
        String notes,

        Instant createdAt,
        Instant updatedAt,

        Long createdBy,
        Long updatedBy

) {}
