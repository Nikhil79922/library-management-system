package com.nikkssy.library_management.dto.ratelimit;

import com.nikkssy.library_management.entity.enums.RateLimitAlgorithm;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.Duration;

public record RateLimitPolicy(

        @NotNull
        RateLimitAlgorithm algorithm,

        @Positive
        long limit,

        Duration window,

        @DecimalMin("1.0")
        double capacity,

        @DecimalMin(value = "0.000001")
        double refillRatePerSecond,

        @DecimalMin("0.000001")
        double requestCost,

        Duration idleTtl

) {
}