package com.nikkssy.library_management.controllers.BookLoanController;

import com.nikkssy.library_management.dto.bookLoan.request.BookLoanSearchSpecification;
import com.nikkssy.library_management.dto.bookLoan.request.CreateBookLoanRequest;
import com.nikkssy.library_management.dto.bookLoan.request.FoundBookRequest;
import com.nikkssy.library_management.dto.bookLoan.request.MarkLostRequest;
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
 * Admin APIs. Swagger tag and bearerAuth requirement are assigned by OpenApiConfig
 * from the URL prefix (/api/admin/book-loans). Admin-only access is enforced in the
 * security config (/api/admin/** requires ROLE_ADMIN).
 */
@RestController
@RequestMapping("/api/admin/book-loans")
@RequiredArgsConstructor
@Validated
public class AdminBookLoanController {

    private final BookLoanService bookLoanService;


    // =========================================
    // CHECK OUT FOR A USER
    // =========================================

    @Operation(
            summary = "Check out a book for a user",
            description = "Checks out a book on behalf of the given user, applying the same rules as a member checkout "
                    + "(valid subscription, no overdue loans, no unpaid fines, available copy, plan limit, 5 to 50 days)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Book checked out successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid checkout details or validation failure"),
            @ApiResponse(responseCode = "403", description = "User account inactive, subscription expired, overdue loans, unpaid fines, book inactive or unavailable, already checked out, plan limit reached, or administrator access required"),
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
            description = """
                    Marks an active loan (`CHECKED_OUT` or `OVERDUE`) as returned. The request body is optional.

                    **Condition**
                    - `GOOD` (default): loan becomes `RETURNED` and the copy goes back to stock
                    - `DAMAGED`: loan becomes `DAMAGED`, the copy comes off the book's total, and a `damageFine` greater than 0 is required

                    **Fines**
                    - A `DAMAGE` fine is recorded for damaged returns
                    - An `OVERDUE` fine (by default Rs 5 per started day, max Rs 500) is recorded when the book is late
                    - A `damageFine` sent with a `GOOD` condition is rejected
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Book checked in successfully"),
            @ApiResponse(responseCode = "400", description = "Loan is not active, damage charge missing or invalid, damage charge sent for a good return, or notes too long"),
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
    // LOST
    // =========================================

    @Operation(
            summary = "Report a book as lost",
            description = """
                    Marks an active loan (`CHECKED_OUT` or `OVERDUE`) as `LOST`.

                    **Rules**
                    - A replacement charge greater than 0 is required
                    - The overdue fine up to now is recorded (by default Rs 5 per started day, max Rs 500)
                    - A `LOST` fine with the replacement charge is recorded
                    - The copy comes off the book's total. If the book turns up later, use `/found`
                    - Pending fines block the member's new checkouts and renewals
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Loan marked as lost"),
            @ApiResponse(responseCode = "400", description = "Loan is not active, replacement charge is invalid, or notes too long"),
            @ApiResponse(responseCode = "403", description = "Administrator access required"),
            @ApiResponse(responseCode = "404", description = "Book loan not found")
    })
    @PatchMapping("/{loanId}/lost")
    public ResponseEntity<SuccessResponse<BookLoanResponse>> markAsLost(
            @Parameter(description = "ID of the lost loan", example = "1")
            @PathVariable Long loanId,
            @Valid @RequestBody MarkLostRequest request) {

        BookLoanResponse resData = bookLoanService.markAsLost(loanId, request);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Book loan marked as lost",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }


    // =========================================
    // FOUND
    // =========================================

    @Operation(
            summary = "Mark a lost book as found",
            description = """
                    Reverses a lost report. Only for loans that are `LOST`. The request body is optional.

                    **Condition**
                    - `GOOD` (default): loan becomes `RETURNED` and the copy goes back to stock
                    - `DAMAGED`: loan becomes `DAMAGED`, the copy stays written off, and a `damageFine` greater than 0 is required

                    **Money**
                    - What is unpaid of the replacement charge is waived
                    - With `refundReplacement = true`, what was already paid of it is refunded
                    - The overdue fine stays
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Book marked as found"),
            @ApiResponse(responseCode = "400", description = "Loan is not lost, damage charge missing or invalid, or an online payment for the replacement charge is in progress"),
            @ApiResponse(responseCode = "403", description = "Administrator access required"),
            @ApiResponse(responseCode = "404", description = "Book loan not found")
    })
    @PatchMapping("/{loanId}/found")
    public ResponseEntity<SuccessResponse<BookLoanResponse>> markAsFound(
            @Parameter(description = "ID of the lost loan", example = "1")
            @PathVariable Long loanId,
            @Valid @RequestBody(required = false) FoundBookRequest request) {

        BookLoanResponse resData = bookLoanService.markAsFound(loanId, request);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Book marked as found",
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
            @ApiResponse(responseCode = "400", description = "Invalid search filters, sort field or pagination parameters"),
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
            @ApiResponse(responseCode = "400", description = "Invalid status, sort field or pagination parameters"),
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
            @ApiResponse(responseCode = "400", description = "Invalid sort field or pagination parameters"),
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