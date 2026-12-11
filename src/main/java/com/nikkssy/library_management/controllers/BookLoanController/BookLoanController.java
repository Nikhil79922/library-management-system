package com.nikkssy.library_management.controllers.BookLoanController;

import com.nikkssy.library_management.dto.bookLoan.request.CreateBookLoanRequest;
import com.nikkssy.library_management.dto.bookLoan.response.BookLoanResponse;
import com.nikkssy.library_management.dto.commonRes.PageResponse;
import com.nikkssy.library_management.dto.commonRes.SuccessResponse;
import com.nikkssy.library_management.entity.enums.BookLoanStatus;
import com.nikkssy.library_management.services.impl.BookLoanService;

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
 * Member APIs. Swagger tag and bearerAuth requirement are assigned by OpenApiConfig
 * from the URL prefix (/api/book-loans), so no @Tag or @SecurityRequirement is needed here.
 */
@RestController
@RequestMapping("/api/book-loans")
@RequiredArgsConstructor
@Validated
public class BookLoanController {

    private final BookLoanService bookLoanService;

    @Operation(
            summary = "Check out a book",
            description = """
                    Checks out a book for the authenticated member.

                    **Rules**
                    - Account must be enabled
                    - Must have an active, valid (non-expired) subscription
                    - No overdue loans
                    - No unpaid (`PENDING`) fines
                    - Book must exist, be active and have at least one available copy
                    - The same book cannot be checked out twice at once
                    - Active loans must be below the plan's `maxBooksAllowed`
                    - Loan duration: 5 to 50 days
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Book checked out successfully"),
            @ApiResponse(responseCode = "400", description = "Validation failure (e.g. duration outside 5-50 days)"),
            @ApiResponse(responseCode = "403", description = "Inactive account, expired subscription, overdue loans, unpaid fines, inactive or unavailable book, already checked out, or plan limit reached"),
            @ApiResponse(responseCode = "404", description = "Book not found or no active subscription")
    })
    @PostMapping
    public ResponseEntity<SuccessResponse<BookLoanResponse>> checkOutBook(
            @Valid @RequestBody CreateBookLoanRequest request) {

        BookLoanResponse resData = bookLoanService.checkOutBook(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(
                new SuccessResponse<>(
                        true,
                        "Book checked out successfully",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.CREATED.value()
                )
        );
    }

    @Operation(
            summary = "Renew a book loan",
            description = """
                    Extends the due date by **7 days**.

                    **Rules**
                    - Loan must belong to you
                    - Subscription must be active and valid
                    - Loan status must be `CHECKED_OUT` and not overdue
                    - No unpaid (`PENDING`) fines
                    - Maximum **2 renewals** per loan
                    - Total loan duration cannot exceed **50 days**
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Loan renewed successfully"),
            @ApiResponse(responseCode = "400", description = "Renewal would exceed the 50-day maximum"),
            @ApiResponse(responseCode = "403", description = "Not your loan, subscription expired, loan overdue or not active, unpaid fines, or renewal limit reached"),
            @ApiResponse(responseCode = "404", description = "Loan or active subscription not found")
    })
    @PatchMapping("/{loanId}/renew")
    public ResponseEntity<SuccessResponse<BookLoanResponse>> renewCheckOut(
            @Parameter(description = "ID of the loan to renew", example = "1")
            @PathVariable Long loanId) {

        BookLoanResponse resData = bookLoanService.renewCheckOut(loanId);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Book loan renewed successfully",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }

    @Operation(
            summary = "Get my book loans",
            description = "Returns the authenticated member's loans with pagination. "
                    + "Optionally filter by status. Default page size is 10, newest checkout first."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Book loans retrieved successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid status or pagination parameters")
    })
    @GetMapping("/me")
    public ResponseEntity<SuccessResponse<PageResponse<BookLoanResponse>>> getMyBookLoans(

            @Parameter(description = "Filter by loan status (optional)", example = "CHECKED_OUT")
            @RequestParam(required = false) BookLoanStatus status,

            @ParameterObject
            @PageableDefault(
                    size = 10,
                    sort = "checkoutDate",
                    direction = Sort.Direction.DESC
            )
            Pageable pageable) {

        PageResponse<BookLoanResponse> resData =
                bookLoanService.getMyBookLoans(status, pageable);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Book loans retrieved successfully",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }
}