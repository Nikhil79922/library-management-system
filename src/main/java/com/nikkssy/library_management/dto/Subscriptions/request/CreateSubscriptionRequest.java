package com.nikkssy.library_management.dto.Subscriptions.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CreateSubscriptionRequest(

        @NotNull(message = "Subscription plan ID is required")
        @Positive(message = "Subscription plan ID must be positive")
        Long planId,

        @Size(max = 1000, message = "Notes cannot exceed 1000 characters")
        String notes

) {}
