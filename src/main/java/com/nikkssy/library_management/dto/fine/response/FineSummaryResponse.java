package com.nikkssy.library_management.dto.fine.response;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

@Schema(description = "Summary of a member's unpaid fines")
public record FineSummaryResponse(

        @Schema(description = "Total of all PENDING fines in INR", example = "125.00")
        BigDecimal totalPending,

        @Schema(description = "Number of PENDING fines", example = "2")
        long pendingCount,

        @Schema(description = "True while the member is blocked from checkout and renewal", example = "true")
        boolean borrowingBlocked
) {}