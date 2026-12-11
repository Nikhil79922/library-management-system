package com.nikkssy.library_management.services.helper.fines;

import com.nikkssy.library_management.config.library.LibraryProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;

/** The late fine, worked out in one place: the recorded fine and the running estimate always agree. */
@Component
@RequiredArgsConstructor
public class OverdueFineCalculator {

    private static final long SECONDS_PER_DAY = 86_400L;

    private final LibraryProperties properties;

    /** lateDays is 0, and amount 0.00, when the book is on time. */
    public record OverdueFine(long lateDays, BigDecimal amount, boolean capped) {
    }

    public OverdueFine calculate(Instant dueDate, Instant until) {

        long lateDays = lateDays(dueDate, until);

        BigDecimal uncapped = properties.fines().perDay().multiply(BigDecimal.valueOf(lateDays));
        BigDecimal cap = properties.fines().maxOverdue();

        return new OverdueFine(
                lateDays,
                uncapped.min(cap).setScale(2, RoundingMode.HALF_UP),
                uncapped.compareTo(cap) > 0
        );
    }

    /** Started days late: any part of a day counts as a full day. */
    private long lateDays(Instant dueDate, Instant until) {

        if (dueDate == null || !until.isAfter(dueDate)) {
            return 0;
        }

        long seconds = Duration.between(dueDate, until).getSeconds();
        return (seconds + SECONDS_PER_DAY - 1) / SECONDS_PER_DAY;
    }
}
