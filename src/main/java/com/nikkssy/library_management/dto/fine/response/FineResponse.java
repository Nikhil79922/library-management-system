package com.nikkssy.library_management.dto.fine.response;

import com.nikkssy.library_management.entity.enums.FineSettlementSource;
import com.nikkssy.library_management.entity.enums.FineStatus;
import com.nikkssy.library_management.entity.enums.FineType;
import com.nikkssy.library_management.entity.enums.PaymentStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;

@Schema(description = "A fine charged to a member for an overdue, damaged or lost book")
public record FineResponse(

        @Schema(description = "Fine ID", example = "1")
        Long id,

        @Schema(description = "ID of the member who owes the fine", example = "12")
        Long userId,

        @Schema(description = "ID of the loan that caused the fine", example = "45")
        Long bookLoanId,

        @Schema(description = "Title of the book on the loan", example = "Clean Code")
        String bookTitle,

        @Schema(description = "Why the fine was charged", example = "OVERDUE")
        FineType type,

        @Schema(description = "Fine amount in INR", example = "75.00")
        BigDecimal amount,

        @Schema(description = "PENDING until it is paid or waived", example = "PENDING")
        FineStatus status,

        @Schema(description = "Reason or notes recorded with the fine", example = "Returned/reported 15 day(s) late")
        String reason,

        @Schema(description = "When the fine was paid or waived. Null while pending")
        Instant settledDate,

        @Schema(description = "How the fine was settled. Null while pending")
        FineSettlementSource settlementSource,

        @Schema(description = "Latest online payment attempt for this fine. Null if none", example = "88")
        Long paymentId,

        @Schema(description = "Status of that payment. Null if none", example = "CONFIRMED")
        PaymentStatus paymentStatus,

        @Schema(description = "Paid so far, in INR", example = "25.00")
        BigDecimal paidAmount,

        @Schema(description = "Still to pay, in INR. 0 once the fine is paid or waived", example = "50.00")
        BigDecimal outstandingAmount,

        @Schema(description = "Sent back so far, in INR", example = "0.00")
        BigDecimal refundedAmount,

        @Schema(description = "Why it was waived. Only admins see this")
        String waiverReason,

        @Schema(description = "Admin who settled it. Only admins see this")
        Long settledById,

        @Schema(description = "Name of the admin who settled it. Only admins see this")
        String settledByName,

        @Schema(description = "When the fine was created")
        Instant createdAt
) {}