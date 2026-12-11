package com.nikkssy.library_management.services.impl;

import com.nikkssy.library_management.dto.bookLoan.request.BookLoanSearchSpecification;
import com.nikkssy.library_management.dto.bookLoan.request.CreateBookLoanRequest;
import com.nikkssy.library_management.dto.bookLoan.request.FoundBookRequest;
import com.nikkssy.library_management.dto.bookLoan.request.MarkLostRequest;
import com.nikkssy.library_management.dto.bookLoan.request.ReturnBookLoanRequest;
import com.nikkssy.library_management.dto.bookLoan.response.BookLoanResponse;
import com.nikkssy.library_management.dto.commonRes.PageResponse;
import com.nikkssy.library_management.entity.enums.BookLoanStatus;
import org.springframework.data.domain.Pageable;

public interface BookLoanService {

    // ---------- member ----------

    BookLoanResponse checkOutBook(CreateBookLoanRequest request);

    BookLoanResponse renewCheckOut(Long loanId);

    PageResponse<BookLoanResponse> getMyBookLoans(BookLoanStatus bookLoanStatus, Pageable pageRequest);

    // ---------- admin ----------

    BookLoanResponse checkOutBookForUser(Long userId, CreateBookLoanRequest request);

    BookLoanResponse checkInBook(Long loanId, ReturnBookLoanRequest request);

    BookLoanResponse markAsLost(Long loanId, MarkLostRequest request);

    /** A LOST book turned up. The request may be null. */
    BookLoanResponse markAsFound(Long loanId, FoundBookRequest request);

    BookLoanResponse getLoanById(Long loanId);

    PageResponse<BookLoanResponse> getBookLoans(BookLoanSearchSpecification searchSpecification, Pageable pageRequest);

    PageResponse<BookLoanResponse> getUserBookLoans(Long userId, BookLoanStatus bookLoanStatus, Pageable pageRequest);

    PageResponse<BookLoanResponse> getOverdueLoans(Pageable pageRequest);

    // ---------- job ----------

    /** Stores OVERDUE on loans past their due date. Returns how many changed. */
    int markOverdueLoans();
}
