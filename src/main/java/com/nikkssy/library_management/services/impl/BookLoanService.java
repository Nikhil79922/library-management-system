
package com.nikkssy.library_management.services.impl;

import com.nikkssy.library_management.dto.bookLoan.request.CreateBookLoanRequest;
import com.nikkssy.library_management.dto.bookLoan.request.ReturnBookLoanRequest;
import com.nikkssy.library_management.dto.bookLoan.request.BookLoanSearchSpecification;
import com.nikkssy.library_management.dto.bookLoan.response.BookLoanResponse;
import com.nikkssy.library_management.dto.commonRes.PageResponse;
import com.nikkssy.library_management.entity.enums.BookLoanStatus;
import com.nikkssy.library_management.dto.bookLoan.request.MarkLostRequest;
import org.springframework.data.domain.Pageable;

public interface BookLoanService {

    // Checkout
    BookLoanResponse checkOutBook(CreateBookLoanRequest request);

    // Admin checkout on behalf of a user
    BookLoanResponse checkOutBookForUser(
            Long userId,
            CreateBookLoanRequest request
    );

    // Return
    BookLoanResponse checkInBook(
            Long loanId,
            ReturnBookLoanRequest request
    );

    // Renewal
    BookLoanResponse renewCheckOut(
            Long loanId
    );

    // Individual loan details
    BookLoanResponse getLoanById(Long loanId);

    // Authenticated user's loans
    PageResponse<BookLoanResponse> getMyBookLoans(
            BookLoanStatus bookLoanStatus,
            Pageable pageRequest
    );

    // Admin: search/filter all loans
    PageResponse<BookLoanResponse> getBookLoans(
            BookLoanSearchSpecification searchSpecification,
            Pageable pageRequest
    );

    // Admin: loans belonging to a particular user
    PageResponse<BookLoanResponse> getUserBookLoans(
            Long userId,
            BookLoanStatus bookLoanStatus,
            Pageable pageRequest
    );

    // Overdue loans
    PageResponse<BookLoanResponse> getOverdueLoans(
            Pageable pageRequest
    );

    BookLoanResponse markAsLost(Long loanId, MarkLostRequest request);
}
