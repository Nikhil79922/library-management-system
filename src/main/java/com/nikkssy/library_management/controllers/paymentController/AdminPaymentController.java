
package com.nikkssy.library_management.controllers.paymentController;

import com.nikkssy.library_management.dto.commonRes.PageResponse;
import com.nikkssy.library_management.dto.commonRes.SuccessResponse;
import com.nikkssy.library_management.dto.payment.response.PaymentResponse;
import com.nikkssy.library_management.dto.refund.response.RefundResponse;
import com.nikkssy.library_management.entity.enums.PaymentType;
import com.nikkssy.library_management.entity.enums.RefundStatus;
import com.nikkssy.library_management.services.impl.PaymentService;
import com.nikkssy.library_management.services.impl.RefundService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

import lombok.RequiredArgsConstructor;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/admin/payments")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(
        name = "Admin Payments",
        description = "Administrative payment management APIs"
)
public class AdminPaymentController {

    private final PaymentService paymentService;
    private final RefundService refundService;

    @GetMapping
    @Operation(
            summary = "Get all payments",
            description = "Returns a paginated list of payment records, optionally only those of one type."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Payments fetched successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid pagination parameters"),
            @ApiResponse(responseCode = "401", description = "Unauthorized"),
            @ApiResponse(responseCode = "403", description = "Forbidden")
    })
    public ResponseEntity<SuccessResponse<PageResponse<PaymentResponse>>> getAllPayments(
            @Parameter(description = "Filter by payment type (optional)", example = "FINE")
            @RequestParam(required = false) PaymentType paymentType,

            @ParameterObject
            @PageableDefault(
                    sort = "id",
                    direction = Sort.Direction.DESC
            ) Pageable pageable
    ) {

        PageResponse<PaymentResponse> response =
                paymentService.getAllPayments(paymentType, pageable);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Payments fetched successfully",
                        response,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }

    @GetMapping("/refunds")
    @Operation(
            summary = "Get refunds",
            description = "Returns refunds with pagination, optionally filtered by status. Newest first. "
                    + "Online refunds are sent to the gateway about once a minute; a `FAILED` one waits for a retry."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Refunds fetched successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid status, sort field or pagination parameters"),
            @ApiResponse(responseCode = "403", description = "Forbidden")
    })
    public ResponseEntity<SuccessResponse<PageResponse<RefundResponse>>> getRefunds(
            @Parameter(description = "Filter by refund status (optional)", example = "FAILED")
            @RequestParam(required = false) RefundStatus status,

            @ParameterObject
            @PageableDefault(
                    sort = "id",
                    direction = Sort.Direction.DESC
            ) Pageable pageable
    ) {

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Refunds fetched successfully",
                        refundService.getRefunds(status, pageable),
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }

    @PatchMapping("/refunds/{refundId}/retry")
    @Operation(
            summary = "Retry a failed refund",
            description = "Queues a `FAILED` refund to be sent to the gateway again."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Refund queued"),
            @ApiResponse(responseCode = "400", description = "Refund has not failed"),
            @ApiResponse(responseCode = "403", description = "Forbidden"),
            @ApiResponse(responseCode = "404", description = "Refund not found")
    })
    public ResponseEntity<SuccessResponse<RefundResponse>> retryRefund(
            @Parameter(description = "ID of the refund", example = "1")
            @PathVariable Long refundId
    ) {

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Refund queued",
                        refundService.retry(refundId),
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }

    @PatchMapping("/refunds/{refundId}/complete")
    @Operation(
            summary = "Mark a failed refund as done",
            description = "For a `FAILED` refund whose money was sent back some other way, such as in the gateway's "
                    + "dashboard or in cash. It is not sent again."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Refund marked as done"),
            @ApiResponse(responseCode = "400", description = "Refund has not failed"),
            @ApiResponse(responseCode = "403", description = "Forbidden"),
            @ApiResponse(responseCode = "404", description = "Refund not found")
    })
    public ResponseEntity<SuccessResponse<RefundResponse>> completeRefund(
            @Parameter(description = "ID of the refund", example = "1")
            @PathVariable Long refundId
    ) {

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Refund marked as done",
                        refundService.markDone(refundId),
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }
}
