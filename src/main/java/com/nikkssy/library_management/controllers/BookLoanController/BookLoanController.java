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
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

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

@RestController
@RequestMapping("/api/book-loans")
@RequiredArgsConstructor
@Validated
@Tag(
        name = "Book Loans",
        description = "APIs for members to check out, renew and track their borrowed books"
)
@SecurityRequirement(name = "bearerAuth")
public class BookLoanController {

    private final BookLoanService bookLoanService;

    @Operation(
            summary = "Check out a book",
            description = "Checks out a book for the authenticated member. Requires an active subscription, "
                    + "no overdue loans, an available copy and a checkout limit that has not been reached."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Book checked out successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid checkout details or validation failure"),
            @ApiResponse(responseCode = "403", description = "Checkout not allowed (overdue books, limit reached, book unavailable or inactive account)"),
            @ApiResponse(responseCode = "404", description = "Book or active subscription not found")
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
            description = "Extends the due date of one of your active, non-overdue loans, "
                    + "up to the maximum number of renewals allowed."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Loan renewed successfully"),
            @ApiResponse(responseCode = "400", description = "Renewal would exceed the maximum loan duration"),
            @ApiResponse(responseCode = "403", description = "Not your loan, overdue, or renewal limit reached"),
            @ApiResponse(responseCode = "404", description = "Book loan not found")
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