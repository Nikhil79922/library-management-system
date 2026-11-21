package com.nikkssy.library_management.dto.ratelimit;

public record RateLimitCounter(
        long currentCount,
        long remainingTtlMillis
) {}