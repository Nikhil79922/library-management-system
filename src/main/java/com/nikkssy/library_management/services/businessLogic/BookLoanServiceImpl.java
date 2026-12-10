package com.nikkssy.library_management.services.businessLogic;

import com.nikkssy.library_management.dto.bookLoan.request.BookLoanSearchSpecification;
import com.nikkssy.library_management.dto.bookLoan.request.CreateBookLoanRequest;
import com.nikkssy.library_management.dto.bookLoan.request.ReturnBookLoanRequest;
import com.nikkssy.library_management.dto.bookLoan.response.BookLoanResponse;
import com.nikkssy.library_management.dto.commonRes.PageResponse;
import com.nikkssy.library_management.entity.BookLoan;
import com.nikkssy.library_management.entity.Users;
import com.nikkssy.library_management.entity.enums.BookLoanStatus;
import com.nikkssy.library_management.exception.ForbiddenException;
import com.nikkssy.library_management.exception.NotFoundException;
import com.nikkssy.library_management.mapper.BookLoanMapper;
import com.nikkssy.library_management.repository.BookLoanRepository;
import com.nikkssy.library_management.repository.BookRepository;
import com.nikkssy.library_management.repository.UserRepository;
import com.nikkssy.library_management.services.impl.BookLoanService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class BookLoanServiceImpl implements BookLoanService {

    private final BookLoanRepository bookLoanRepository;
    private final BookLoanMapper bookLoanMapper;
    private final UserRepository userRepository;
    private final BookRepository bookRepository;


    @Override
    public BookLoanResponse checkOutBook(CreateBookLoanRequest request) {


    }

    @Override
    public BookLoanResponse checkOutBookForUser(Long userId, CreateBookLoanRequest request) {
        Users userDetails = getCurrentUser();

        return null;
    }

    @Override
    public BookLoanResponse checkInBook(Long loanId, ReturnBookLoanRequest request) {
        return null;
    }

    @Override
    public BookLoanResponse renewCheckOut(Long loanId) {
        return null;
    }

    @Override
    public BookLoanResponse getLoanById(Long loanId) {
        BookLoan bookLoan = bookLoanRepository.findById(loanId).orElseThrow(
                () -> new NotFoundException("Book Loan with id " + loanId + " not found")
        );
        return bookLoanMapper.toResponse(bookLoan);
    }

    @Override
    public PageResponse<BookLoanResponse> getMyBookLoans(BookLoanStatus bookLoanStatus, Pageable pageRequest) {
        return null;
    }

    @Override
    public PageResponse<BookLoanResponse> getBookLoans(BookLoanSearchSpecification searchSpecification, Pageable pageRequest) {
        return null;
    }

    @Override
    public PageResponse<BookLoanResponse> getUserBookLoans(Long userId, BookLoanStatus bookLoanStatus, Pageable pageRequest) {
        return null;
    }

    @Override
    public PageResponse<BookLoanResponse> getOverdueLoans(Pageable pageRequest) {
        return null;
    }


    private Users getCurrentUser() {
        // 3. Get authenticated user
        String username = SecurityContextHolder
                .getContext()
                .getAuthentication()
                .getName();

        Users user = userRepository.findByUsernameForUpdate(username)
                .orElseThrow(() ->
                        new NotFoundException(
                                "User not found with username: " + username
                        )
                );

        // 4. Verify user is enabled
        if (!user.getEnabled()) {
            throw new ForbiddenException(
                    "Your account is inactive. Please contact support."
            );
        }


        return user;
    }
}
