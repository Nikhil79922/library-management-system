package com.nikkssy.library_management.services;

import com.nikkssy.library_management.services.helper.fines.OverdueFineCalculator;
import com.nikkssy.library_management.services.helper.fines.OverdueFineCalculator.OverdueFine;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class OverdueFineCalculatorTest {

    private static final Instant DUE = Instant.parse("2026-12-01T10:00:00Z");

    private final OverdueFineCalculator calculator = new OverdueFineCalculator(TestData.properties());

    private OverdueFine after(Duration late) {
        return calculator.calculate(DUE, DUE.plus(late));
    }

    @Test
    void onTimeCostsNothing() {
        assertThat(after(Duration.ZERO)).isEqualTo(new OverdueFine(0, new BigDecimal("0.00"), false));
        assertThat(after(Duration.ofDays(-3)).amount()).isEqualByComparingTo("0");
    }

    @Test
    void anyPartOfADayIsAWholeDay() {
        assertThat(after(Duration.ofSeconds(1))).isEqualTo(new OverdueFine(1, new BigDecimal("5.00"), false));
        assertThat(after(Duration.ofDays(1))).isEqualTo(new OverdueFine(1, new BigDecimal("5.00"), false));
        assertThat(after(Duration.ofDays(1).plusSeconds(1)).lateDays()).isEqualTo(2);
    }

    @Test
    void theFineIsCappedButTheDaysAreNot() {
        assertThat(after(Duration.ofDays(100))).isEqualTo(new OverdueFine(100, new BigDecimal("500.00"), false));
        assertThat(after(Duration.ofDays(140))).isEqualTo(new OverdueFine(140, new BigDecimal("500.00"), true));
    }
}
