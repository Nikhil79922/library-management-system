package com.nikkssy.library_management.controllers.BookLoanController;

import com.nikkssy.library_management.dto.bookLoan.request.BookLoanSearchSpecification;
import com.nikkssy.library_management.dto.bookLoan.request.CreateBookLoanRequest;
import com.nikkssy.library_management.dto.bookLoan.request.ReturnBookLoanRequest;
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
@RequestMapping("/api/admin/book-loans")
@RequiredArgsConstructor
@Validated
@Tag(
        name = "Manage Book Loans",
        description = "Administrative APIs for checking books in and out, and monitoring loans"
)
@SecurityRequirement(name = "bearerAuth")
public class AdminBookLoanController {

    private final BookLoanService bookLoanService;


    // =========================================
    // CHECK OUT FOR A USER
    // =========================================

    @Operation(
            summary = "Check out a book for a user",
            description = "Checks out a book on behalf of the given user, applying the same rules as a member checkout."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Book checked out successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid checkout details or validation failure"),
            @ApiResponse(responseCode = "403", description = "Checkout not allowed or administrator access required"),
            @ApiResponse(responseCode = "404", description = "User, book or active subscription not found")
    })
    @PostMapping("/users/{userId}")
    public ResponseEntity<SuccessResponse<BookLoanResponse>> checkOutBookForUser(
            @Parameter(description = "ID of the user borrowing the book", example = "1")
            @PathVariable Long userId,
            @Valid @RequestBody CreateBookLoanRequest request) {

        BookLoanResponse resData = bookLoanService.checkOutBookForUser(userId, request);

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


    // =========================================
    // CHECK IN (RETURN)
    // =========================================

    @Operation(
            summary = "Check in a returned book",
            description = "Marks an active loan as returned and makes the copy available again."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Book checked in successfully"),
            @ApiResponse(responseCode = "400", description = "Loan is not active or invalid request"),
            @ApiResponse(responseCode = "403", description = "Administrator access required"),
            @ApiResponse(responseCode = "404", description = "Book loan not found")
    })
    @PatchMapping("/{loanId}/return")
    public ResponseEntity<SuccessResponse<BookLoanResponse>> checkInBook(
            @Parameter(description = "ID of the loan being returned", example = "1")
            @PathVariable Long loanId,
            @Valid @RequestBody(required = false) ReturnBookLoanRequest request) {

        BookLoanResponse resData = bookLoanService.checkInBook(loanId, request);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Book checked in successfully",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }


    // =========================================
    // GET LOAN BY ID
    // =========================================

    @Operation(
            summary = "Get book loan by ID",
            description = "Retrieves the details of a single book loan."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Book loan retrieved successfully"),
            @ApiResponse(responseCode = "403", description = "Administrator access required"),
            @ApiResponse(responseCode = "404", description = "Book loan not found")
    })
    @GetMapping("/{loanId}")
    public ResponseEntity<SuccessResponse<BookLoanResponse>> getLoanById(
            @Parameter(description = "Unique ID of the loan", example = "1")
            @PathVariable Long loanId) {

        BookLoanResponse resData = bookLoanService.getLoanById(loanId);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Book loan retrieved successfully",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }


    // =========================================
    // SEARCH LOANS
    // =========================================

    @Operation(
            summary = "Search book loans",
            description = "Searches all loans using the available filters with pagination and sorting. "
                    + "Default page size is 10, newest checkout first."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Book loans search completed successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid search filters or pagination parameters"),
            @ApiResponse(responseCode = "403", description = "Administrator access required")
    })
    @GetMapping("/search")
    public ResponseEntity<SuccessResponse<PageResponse<BookLoanResponse>>> searchBookLoans(

            @Valid
            @ParameterObject
            @ModelAttribute BookLoanSearchSpecification filter,

            @ParameterObject
            @PageableDefault(
                    size = 10,
                    sort = "checkoutDate",
                    direction = Sort.Direction.DESC
            )
            Pageable pageable) {

        PageResponse<BookLoanResponse> resData =
                bookLoanService.getBookLoans(filter, pageable);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Book loans search completed successfully",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }


    // =========================================
    // LOANS OF A USER
    // =========================================

    @Operation(
            summary = "Get a user's book loans",
            description = "Returns the loans of the given user with pagination. Optionally filter by status."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Book loans retrieved successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid status or pagination parameters"),
            @ApiResponse(responseCode = "403", description = "Administrator access required"),
            @ApiResponse(responseCode = "404", description = "User not found")
    })
    @GetMapping("/users/{userId}")
    public ResponseEntity<SuccessResponse<PageResponse<BookLoanResponse>>> getUserBookLoans(
            @Parameter(description = "ID of the user", example = "1")
            @PathVariable Long userId,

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
                bookLoanService.getUserBookLoans(userId, status, pageable);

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


    // =========================================
    // OVERDUE LOANS
    // =========================================

    @Operation(
            summary = "Get overdue loans",
            description = "Returns all loans that are past their due date and not yet returned, "
                    + "with pagination. Oldest due date first."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Overdue loans retrieved successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid pagination parameters"),
            @ApiResponse(responseCode = "403", description = "Administrator access required")
    })
    @GetMapping("/overdue")
    public ResponseEntity<SuccessResponse<PageResponse<BookLoanResponse>>> getOverdueLoans(

            @ParameterObject
            @PageableDefault(
                    size = 10,
                    sort = "dueDate",
                    direction = Sort.Direction.ASC
            )
            Pageable pageable) {

        PageResponse<BookLoanResponse> resData =
                bookLoanService.getOverdueLoans(pageable);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Overdue loans retrieved successfully",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }
}