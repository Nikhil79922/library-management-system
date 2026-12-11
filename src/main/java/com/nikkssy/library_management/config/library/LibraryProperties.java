package com.nikkssy.library_management.config.library;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.Duration;

/**
 * Library policy. Every value has a default, so nothing is required in application.yml:
 *
 * <pre>
 * app:
 *   library:
 *     loans:
 *       max-renewals: 2
 *       renewal-extension-days: 7
 *     fines:
 *       per-day: 5.00
 *       max-overdue: 500.00
 *     payments:
 *       pending-timeout: 30m
 *       processing-timeout: 24h
 * </pre>
 *
 * The 5 to 50 day loan length is not here: it is also a database CHECK on books_loan.
 */
@Validated
@ConfigurationProperties(prefix = "app.library")
public record LibraryProperties(

        @Valid @DefaultValue Loans loans,
        @Valid @DefaultValue Fines fines,
        @Valid @DefaultValue Payments payments
) {

    /** maxRenewals applies to new loans; a loan keeps the limit it was created with. */
    public record Loans(
            @DefaultValue("2") @Min(0) int maxRenewals,
            @DefaultValue("7") @Min(1) int renewalExtensionDays
    ) {
    }

    public record Fines(
            @DefaultValue("5.00") @NotNull @Positive BigDecimal perDay,
            @DefaultValue("500.00") @NotNull @Positive BigDecimal maxOverdue
    ) {
    }

    /** How long an unfinished payment may stay open before the stale payment job cancels it. */
    public record Payments(
            @DefaultValue("30m") @NotNull Duration pendingTimeout,
            @DefaultValue("24h") @NotNull Duration processingTimeout
    ) {
    }
}
