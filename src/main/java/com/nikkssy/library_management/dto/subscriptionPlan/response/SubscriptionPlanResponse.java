package com.nikkssy.library_management.dto.subscriptionPlan.response;
import java.math.BigDecimal;
import java.time.Instant;

public record SubscriptionPlanResponse(
        Long id,
        String planCode,
        String name,
        String description,
        Integer durationDays,
        BigDecimal price,
        String currency,
        Integer maxBooksAllowed,
        Integer maxDaysPerBook,
        Integer displayOrder,
        boolean active,
        boolean featured,
        String badgeText,
        Instant createdAt,
        Instant updatedAt,
        Long createdBy,
        Long updatedBy
) {}
