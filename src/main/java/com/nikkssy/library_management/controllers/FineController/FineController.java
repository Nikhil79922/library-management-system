package com.nikkssy.library_management.controllers.FineController;

import com.nikkssy.library_management.dto.commonRes.PageResponse;
import com.nikkssy.library_management.dto.commonRes.SuccessResponse;
import com.nikkssy.library_management.dto.fine.request.CreateFinePaymentRequest;
import com.nikkssy.library_management.dto.fine.response.FineHistoryResponse;
import com.nikkssy.library_management.dto.fine.response.FinePolicyResponse;
import com.nikkssy.library_management.dto.fine.response.FineResponse;
import com.nikkssy.library_management.dto.fine.response.FineSummaryResponse;
import com.nikkssy.library_management.dto.payment.response.PaymentOrderResponse;
import com.nikkssy.library_management.entity.enums.FineStatus;
import com.nikkssy.library_management.services.impl.FineService;
import com.nikkssy.library_management.services.impl.PaymentService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

/**
 * Member APIs for fines. Swagger tag and bearerAuth requirement are assigned by
 * OpenApiConfig from the URL prefix (/api/fines).
 */
@RestController
@RequestMapping("/api/fines")
@RequiredArgsConstructor
@Validated
public class FineController {

    private final FineService fineService;
    private final PaymentService paymentService;


    @Operation(
            summary = "Get my fines",
            description = "Returns your fines with pagination. Optionally filter by status. "
                    + "Pending fines block new checkouts and renewals. Newest first."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Fines retrieved successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid status, sort field or pagination parameters")
    })
    @GetMapping("/me")
    public ResponseEntity<SuccessResponse<PageResponse<FineResponse>>> getMyFines(

            @Parameter(description = "Filter by fine status (optional)", example = "PENDING")
            @RequestParam(required = false) FineStatus status,

            @ParameterObject
            @PageableDefault(
                    size = 10,
                    sort = "createdAt",
                    direction = Sort.Direction.DESC
            )
            Pageable pageable) {

        PageResponse<FineResponse> resData = fineService.getMyFines(status, pageable);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Fines retrieved successfully",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }


    @Operation(
            summary = "Get my fine summary",
            description = "Returns the total and count of your PENDING fines, "
                    + "and whether they currently block you from checkout and renewal."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Fine summary retrieved successfully")
    })
    @GetMapping("/me/summary")
    public ResponseEntity<SuccessResponse<FineSummaryResponse>> getMyFineSummary() {

        FineSummaryResponse resData = fineService.getMyFineSummary();

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Fine summary retrieved successfully",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }


    @Operation(
            summary = "Get the payment history of my fine",
            description = "Returns every payment made or started for one of your fines, and every refund. Newest first."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Fine history retrieved successfully"),
            @ApiResponse(responseCode = "403", description = "Fine belongs to another user"),
            @ApiResponse(responseCode = "404", description = "Fine not found")
    })
    @GetMapping("/{fineId}/history")
    public ResponseEntity<SuccessResponse<FineHistoryResponse>> getMyFineHistory(
            @Parameter(description = "ID of the fine", example = "1")
            @PathVariable Long fineId) {

        FineHistoryResponse resData = fineService.getMyFineHistory(fineId);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Fine history retrieved successfully",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }


    @Operation(
            summary = "Get the loan and fine policy",
            description = "Returns the late fee, its limit, the renewal rules and how long a payment may stay open."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Policy retrieved successfully")
    })
    @GetMapping("/policy")
    public ResponseEntity<SuccessResponse<FinePolicyResponse>> getPolicy() {

        FinePolicyResponse resData = fineService.getPolicy();

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Policy retrieved successfully",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }


    @Operation(
            summary = "Pay fines online",
            description = """
                    Creates a payment order for your pending fines.

                    **Rules**
                    - Send either `fineIds` or `payAllPending = true`, not both
                    - Every fine must be yours and `PENDING`
                    - A fine with a payment already in progress cannot be paid again
                    - The amount is what the fines still owe. With a single fine you may send a smaller `amount`
                      to pay only part of it; the fine stays `PENDING` until all of it is paid
                    - Complete the payment with the returned link, then call the payment verify endpoint
                      (or wait for the gateway webhook). Fines are marked `PAID` automatically on success
                    - If the payment fails, is cancelled or expires, the fines stay `PENDING` and can be paid again
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Payment order created successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid selection, fine not pending, or payment already in progress"),
            @ApiResponse(responseCode = "403", description = "Fine belongs to another user or account inactive"),
            @ApiResponse(responseCode = "404", description = "One or more fines not found")
    })
    @PostMapping("/pay")
    public ResponseEntity<SuccessResponse<PaymentOrderResponse>> payFines(
            @Valid @RequestBody CreateFinePaymentRequest request) {

        PaymentOrderResponse resData = paymentService.createFinePaymentOrder(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(
                new SuccessResponse<>(
                        true,
                        "Fine payment order created successfully",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.CREATED.value()
                )
        );
    }
}