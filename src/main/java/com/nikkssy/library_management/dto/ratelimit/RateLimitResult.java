package com.nikkssy.library_management.dto.ratelimit;

public record RateLimitResult(
        boolean allowed,
        long limit,
        long attempts,
        long remainingAttempts,
        long retryAfterMillis
) {}