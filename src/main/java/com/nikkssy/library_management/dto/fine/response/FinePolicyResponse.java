package com.nikkssy.library_management.dto.fine.response;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

@Schema(description = "The library's current loan and fine rules")
public record FinePolicyResponse(

        @Schema(description = "Late fine for each started day, in INR", example = "5.00")
        BigDecimal finePerDay,

        @Schema(description = "The most a late fine can reach, in INR", example = "500.00")
        BigDecimal maxOverdueFine,

        @Schema(description = "Days a renewal adds", example = "7")
        int renewalExtensionDays,

        @Schema(description = "Renewals allowed on a new loan", example = "2")
        int maxRenewals,

        @Schema(description = "How long an unfinished payment stays open", example = "30")
        long paymentMinutes
) {}
