package com.nikkssy.library_management.mapper;

import com.nikkssy.library_management.dto.bookLoan.request.CreateBookLoanRequest;
import com.nikkssy.library_management.dto.bookLoan.response.BookLoanResponse;
import com.nikkssy.library_management.entity.Book;
import com.nikkssy.library_management.entity.BookLoan;
import com.nikkssy.library_management.entity.Users;
import com.nikkssy.library_management.entity.enums.BookLoanStatus;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class BookLoanMapper {


    public BookLoan toEntity(
            CreateBookLoanRequest request,
            Users user,
            Book book,
            Instant checkoutDate,
            Instant dueDate,
            Integer maxRenewalCount,
            BookLoanStatus status
    ) {
        BookLoan loan = new BookLoan();

        loan.setUser(user);
        loan.setBook(book);
        loan.setType(request.type());
        loan.setStatus(status);

        loan.setCheckoutDate(checkoutDate);
        loan.setLoanDurationDays(request.requestedDurationDays());
        loan.setDueDate(dueDate);

        loan.setActualReturnDate(null);

        loan.setRenewalCount(0);
        loan.setMaxRenewalCount(maxRenewalCount);

        loan.setNotes(request.notes());

        return loan;
    }


    public BookLoanResponse toResponse(BookLoan loan) {

        return new BookLoanResponse(
                loan.getId(),

                loan.getUser().getId(),

                loan.getBook().getId(),

                loan.getType(),
                loan.getStatus(),

                loan.getCheckoutDate(),
                loan.getDueDate(),
                loan.getActualReturnDate(),

                loan.getRenewalCount(),
                loan.getMaxRenewalCount(),

                loan.getNotes(),

                loan.isOverdue(),
                loan.getOverdueDays(),

                loan.getCreatedAt(),
                loan.getUpdatedAt()
        );
    }
}
