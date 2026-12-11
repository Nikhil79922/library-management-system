package com.nikkssy.library_management.controllers.FineController;

import com.nikkssy.library_management.dto.commonRes.PageResponse;
import com.nikkssy.library_management.dto.commonRes.SuccessResponse;
import com.nikkssy.library_management.dto.fine.request.PayFineRequest;
import com.nikkssy.library_management.dto.fine.request.RefundFineRequest;
import com.nikkssy.library_management.dto.fine.request.WaiveFineRequest;
import com.nikkssy.library_management.dto.fine.response.FineHistoryResponse;
import com.nikkssy.library_management.dto.fine.response.FineResponse;
import com.nikkssy.library_management.dto.fine.response.FineSummaryResponse;
import com.nikkssy.library_management.entity.enums.FineStatus;
import com.nikkssy.library_management.services.impl.FineService;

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
import java.util.List;

/**
 * Admin APIs for fines. Swagger tag and bearerAuth requirement are assigned by
 * OpenApiConfig from the URL prefix (/api/admin/fines). Admin-only access is enforced
 * in the security config (/api/admin/** requires ROLE_ADMIN).
 */
@RestController
@RequestMapping("/api/admin/fines")
@RequiredArgsConstructor
@Validated
public class AdminFineController {

    private final FineService fineService;


    // =========================================
    // SEARCH / LIST
    // =========================================

    @Operation(
            summary = "Search fines",
            description = "Lists all fines with pagination, optionally filtered by status. Newest first."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Fines retrieved successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid status, sort field or pagination parameters"),
            @ApiResponse(responseCode = "403", description = "Administrator access required")
    })
    @GetMapping
    public ResponseEntity<SuccessResponse<PageResponse<FineResponse>>> getFines(

            @Parameter(description = "Filter by fine status (optional)", example = "PENDING")
            @RequestParam(required = false) FineStatus status,

            @ParameterObject
            @PageableDefault(
                    size = 10,
                    sort = "createdAt",
                    direction = Sort.Direction.DESC
            )
            Pageable pageable) {

        PageResponse<FineResponse> resData = fineService.getFines(status, pageable);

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


    // =========================================
    // GET FINE BY ID
    // =========================================

    @Operation(
            summary = "Get fine by ID",
            description = "Retrieves the details of a single fine."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Fine retrieved successfully"),
            @ApiResponse(responseCode = "403", description = "Administrator access required"),
            @ApiResponse(responseCode = "404", description = "Fine not found")
    })
    @GetMapping("/{fineId}")
    public ResponseEntity<SuccessResponse<FineResponse>> getFine(
            @Parameter(description = "Unique ID of the fine", example = "1")
            @PathVariable Long fineId) {

        FineResponse resData = fineService.getFineById(fineId);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Fine retrieved successfully",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }


    // =========================================
    // FINES OF A USER
    // =========================================

    @Operation(
            summary = "Get a user's fines",
            description = "Returns the fines of the given user with pagination. Optionally filter by status."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Fines retrieved successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid status, sort field or pagination parameters"),
            @ApiResponse(responseCode = "403", description = "Administrator access required"),
            @ApiResponse(responseCode = "404", description = "User not found")
    })
    @GetMapping("/users/{userId}")
    public ResponseEntity<SuccessResponse<PageResponse<FineResponse>>> getUserFines(
            @Parameter(description = "ID of the user", example = "1")
            @PathVariable Long userId,

            @Parameter(description = "Filter by fine status (optional)", example = "PENDING")
            @RequestParam(required = false) FineStatus status,

            @ParameterObject
            @PageableDefault(
                    size = 10,
                    sort = "createdAt",
                    direction = Sort.Direction.DESC
            )
            Pageable pageable) {

        PageResponse<FineResponse> resData =
                fineService.getUserFines(userId, status, pageable);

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


    // =========================================
    // FINE SUMMARY OF A USER
    // =========================================

    @Operation(
            summary = "Get a user's fine summary",
            description = "Returns the total and count of the user's PENDING fines, "
                    + "and whether they currently block the user from checkout and renewal."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Fine summary retrieved successfully"),
            @ApiResponse(responseCode = "403", description = "Administrator access required"),
            @ApiResponse(responseCode = "404", description = "User not found")
    })
    @GetMapping("/users/{userId}/summary")
    public ResponseEntity<SuccessResponse<FineSummaryResponse>> getUserFineSummary(
            @Parameter(description = "ID of the user", example = "1")
            @PathVariable Long userId) {

        FineSummaryResponse resData = fineService.getUserFineSummary(userId);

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


    // =========================================
    // FINES OF A LOAN
    // =========================================

    @Operation(
            summary = "Get fines of a loan",
            description = "Returns every fine recorded against the given loan (overdue, damage and lost)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Fines retrieved successfully"),
            @ApiResponse(responseCode = "403", description = "Administrator access required")
    })
    @GetMapping("/loans/{loanId}")
    public ResponseEntity<SuccessResponse<List<FineResponse>>> getLoanFines(
            @Parameter(description = "ID of the loan", example = "1")
            @PathVariable Long loanId) {

        List<FineResponse> resData = fineService.getLoanFines(loanId);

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


    // =========================================
    // SETTLEMENT
    // =========================================

    @Operation(
            summary = "Record a desk payment",
            description = "Records money taken at the desk for a pending fine. The body is optional: without an `amount` "
                    + "everything still owed is paid. The fine becomes `PAID` once nothing is owed. Only `PENDING` fines "
                    + "can be settled, and not while an online payment for the fine is in progress."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Payment recorded"),
            @ApiResponse(responseCode = "400", description = "Fine is not pending, the amount is more than is owed, or an online payment is in progress"),
            @ApiResponse(responseCode = "403", description = "Administrator access required"),
            @ApiResponse(responseCode = "404", description = "Fine not found")
    })
    @PatchMapping("/{fineId}/pay")
    public ResponseEntity<SuccessResponse<FineResponse>> payFine(
            @Parameter(description = "ID of the fine", example = "1")
            @PathVariable Long fineId,
            @Valid @RequestBody(required = false) PayFineRequest request) {

        FineResponse resData = fineService.payFine(fineId, request == null ? null : request.amount());

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        resData.status() == FineStatus.PAID ? "Fine marked as paid" : "Part payment recorded",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }

    @Operation(
            summary = "Waive a fine",
            description = "Cancels the pending fine so the member does not have to pay it. The member can borrow again "
                    + "once all their fines are cleared. Not allowed while an online payment for the fine is in progress. "
                    + "A reason is required, and is kept with the name of the admin."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Fine waived"),
            @ApiResponse(responseCode = "400", description = "Reason is missing, fine is not pending, or an online payment is in progress"),
            @ApiResponse(responseCode = "403", description = "Administrator access required"),
            @ApiResponse(responseCode = "404", description = "Fine not found")
    })
    @PatchMapping("/{fineId}/waive")
    public ResponseEntity<SuccessResponse<FineResponse>> waiveFine(
            @Parameter(description = "ID of the fine", example = "1")
            @PathVariable Long fineId,
            @Valid @RequestBody WaiveFineRequest request) {

        FineResponse resData = fineService.waiveFine(fineId, request.reason());

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Fine waived",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }

    @Operation(
            summary = "Refund a fine",
            description = "Returns money the member paid for a settled fine; without an `amount`, all of it. Money paid "
                    + "online goes back through its gateway within a few minutes. Money paid at the desk is recorded as "
                    + "handed back. The status of the fine does not change."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Refund recorded"),
            @ApiResponse(responseCode = "400", description = "Reason is missing, fine is still pending, or the amount is more than was paid"),
            @ApiResponse(responseCode = "403", description = "Administrator access required"),
            @ApiResponse(responseCode = "404", description = "Fine not found")
    })
    @PostMapping("/{fineId}/refund")
    public ResponseEntity<SuccessResponse<FineResponse>> refundFine(
            @Parameter(description = "ID of the fine", example = "1")
            @PathVariable Long fineId,
            @Valid @RequestBody RefundFineRequest request) {

        FineResponse resData = fineService.refundFine(fineId, request.amount(), request.reason());

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Refund recorded",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }


    // =========================================
    // HISTORY
    // =========================================

    @Operation(
            summary = "Get a fine's payment history",
            description = "Returns every payment made or started for the fine, and every refund. Newest first."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Fine history retrieved successfully"),
            @ApiResponse(responseCode = "403", description = "Administrator access required"),
            @ApiResponse(responseCode = "404", description = "Fine not found")
    })
    @GetMapping("/{fineId}/history")
    public ResponseEntity<SuccessResponse<FineHistoryResponse>> getFineHistory(
            @Parameter(description = "ID of the fine", example = "1")
            @PathVariable Long fineId) {

        FineHistoryResponse resData = fineService.getFineHistory(fineId);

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
}
