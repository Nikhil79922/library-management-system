package com.nikkssy.library_management.dto.fine.response;

import com.nikkssy.library_management.dto.refund.response.RefundResponse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "Everything paid towards a fine and everything sent back, newest first")
public record FineHistoryResponse(
        List<FinePaymentResponse> payments,
        List<RefundResponse> refunds
) {}
