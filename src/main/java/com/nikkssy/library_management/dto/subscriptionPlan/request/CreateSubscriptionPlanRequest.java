package com.nikkssy.library_management.dto.subscriptionPlan.request;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record CreateSubscriptionPlanRequest(

        @NotBlank(message = "Plan code is required")
        @Size(max = 50, message = "Plan code cannot exceed 50 characters")
        String planCode,

        @NotBlank(message = "Plan name is required")
        @Size(max = 100)
        String name,

        @NotBlank(message = "Description is required")
        @Size(max = 1000)
        String description,

        @NotNull(message = "Duration is required")
        @Positive(message = "Duration must be positive")
        Integer durationDays,

        @NotNull(message = "Price is required")
        @DecimalMin(value = "0.00", message = "Price cannot be negative")
        @Digits(integer = 10, fraction = 2)
        BigDecimal price,

        @NotBlank(message = "Currency is required")
        @Pattern(
                regexp = "^[A-Z]{3}$",
                message = "Currency must be a valid three-letter uppercase code"
        )
        String currency,

        @NotNull(message = "Maximum books allowed is required")
        @Positive(message = "Maximum books must be positive")
        Integer maxBooksAllowed,

        @NotNull(message = "Maximum days per book is required")
        @Positive(message = "Maximum days per book must be positive")
        Integer maxDaysPerBook,

        @PositiveOrZero(message = "Display order cannot be negative")
        Integer displayOrder,

        Boolean active,

        Boolean featured,

        @Size(max = 50)
        String badgeText,

        String adminNotes

) {}
