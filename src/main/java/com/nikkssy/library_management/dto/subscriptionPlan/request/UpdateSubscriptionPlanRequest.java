package com.nikkssy.library_management.dto.subscriptionPlan.request;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record UpdateSubscriptionPlanRequest(

        @NotBlank(message = "Plan code is required")
        @Size(max = 50)
        String planCode,

        @NotBlank(message = "Plan name is required")
        @Size(max = 100)
        String name,

        @NotBlank(message = "Description is required")
        @Size(max = 1000)
        String description,

        @NotNull
        @Positive
        Integer durationDays,

        @NotNull
        @DecimalMin("0.00")
        @Digits(integer = 10, fraction = 2)
        BigDecimal price,

        @NotBlank
        @Pattern(regexp = "^[A-Z]{3}$")
        String currency,

        @NotNull
        @Positive
        Integer maxBooksAllowed,

        @NotNull
        @Positive
        Integer maxDaysPerBook,

        @NotNull
        @PositiveOrZero
        Integer displayOrder,

        @NotNull
        Boolean active,

        @NotNull
        Boolean featured,

        @Size(max = 50)
        String badgeText,

        String adminNotes

) {}
