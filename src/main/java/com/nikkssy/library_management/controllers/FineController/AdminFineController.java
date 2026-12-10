package com.nikkssy.library_management.controllers.FineController;

import com.nikkssy.library_management.dto.commonRes.PageResponse;
import com.nikkssy.library_management.dto.commonRes.SuccessResponse;
import com.nikkssy.library_management.dto.fine.response.FineResponse;
import com.nikkssy.library_management.dto.fine.response.FineSummaryResponse;
import com.nikkssy.library_management.entity.enums.FineStatus;
import com.nikkssy.library_management.services.impl.FineService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/admin/fines")
@RequiredArgsConstructor
@Validated
public class AdminFineController {

    private final FineService fineService;

    @Operation(summary = "Search fines",
            description = "Lists all fines, optionally filtered by status. Newest first.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Fines retrieved successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid status or pagination parameters"),
            @ApiResponse(responseCode = "403", description = "Administrator access required")
    })
    @GetMapping
    public ResponseEntity<SuccessResponse<PageResponse<FineResponse>>> getFines(
            @Parameter(description = "Filter by fine status (optional)", example = "PENDING")
            @RequestParam(required = false) FineStatus status,
            @ParameterObject
            @PageableDefault(size = 10, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable) {

        return ok("Fines retrieved successfully", fineService.getFines(status, pageable));
    }

    @Operation(summary = "Get fine by ID")
    @GetMapping("/{fineId}")
    public ResponseEntity<SuccessResponse<FineResponse>> getFine(@PathVariable Long fineId) {
        return ok("Fine retrieved successfully", fineService.getFineById(fineId));
    }

    @Operation(summary = "Get a user's fines")
    @GetMapping("/users/{userId}")
    public ResponseEntity<SuccessResponse<PageResponse<FineResponse>>> getUserFines(
            @PathVariable Long userId,
            @RequestParam(required = false) FineStatus status,
            @ParameterObject
            @PageableDefault(size = 10, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable) {

        return ok("Fines retrieved successfully", fineService.getUserFines(userId, status, pageable));
    }

    @Operation(summary = "Get fines of a loan")
    @GetMapping("/loans/{loanId}")
    public ResponseEntity<SuccessResponse<List<FineResponse>>> getLoanFines(@PathVariable Long loanId) {
        return ok("Fines retrieved successfully", fineService.getLoanFines(loanId));
    }

    @Operation(summary = "Mark a fine as paid",
            description = "Records that the pending fine was paid. Only `PENDING` fines can be settled.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Fine marked as paid"),
            @ApiResponse(responseCode = "400", description = "Fine is not pending"),
            @ApiResponse(responseCode = "403", description = "Administrator access required"),
            @ApiResponse(responseCode = "404", description = "Fine not found")
    })
    @PatchMapping("/{fineId}/pay")
    public ResponseEntity<SuccessResponse<FineResponse>> payFine(@PathVariable Long fineId) {
        return ok("Fine marked as paid", fineService.payFine(fineId));
    }

    @Operation(summary = "Waive a fine",
            description = "Waives the pending fine so the member can borrow again once all fines are cleared.")
    @PatchMapping("/{fineId}/waive")
    public ResponseEntity<SuccessResponse<FineResponse>> waiveFine(@PathVariable Long fineId) {
        return ok("Fine waived", fineService.waiveFine(fineId));
    }

    private <T> ResponseEntity<SuccessResponse<T>> ok(String message, T data) {
        return ResponseEntity.ok(new SuccessResponse<>(
                true, message, data, LocalDateTime.now(), HttpStatus.OK.value()));
    }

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
}