package com.nikkssy.library_management.repository.specification;

import com.nikkssy.library_management.dto.bookLoan.request.BookLoanSearchSpecification;
import com.nikkssy.library_management.entity.BookLoan;
import com.nikkssy.library_management.entity.enums.BookLoanStatus;
import com.nikkssy.library_management.entity.enums.BookLoanType;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;

public final class BookLoanSpecifications {

    private BookLoanSpecifications() {
    }

    public static Specification<BookLoan> hasUser(Long userId) {
        return (root, query, cb) ->
                userId == null ? null : cb.equal(root.get("user").get("id"), userId);
    }

    public static Specification<BookLoan> hasBook(Long bookId) {
        return (root, query, cb) ->
                bookId == null ? null : cb.equal(root.get("book").get("id"), bookId);
    }

    /**
     * LoanScheduler stores OVERDUE a few minutes after a loan goes late. Until then the due date
     * decides, so CHECKED_OUT and OVERDUE are always exact and never list the same loan twice.
     */
    public static Specification<BookLoan> hasStatus(BookLoanStatus status) {

        if (status == BookLoanStatus.OVERDUE) {
            return overdue();
        }

        if (status == BookLoanStatus.CHECKED_OUT) {
            return (root, query, cb) -> cb.and(
                    cb.equal(root.get("status"), status),
                    cb.greaterThanOrEqualTo(root.<Instant>get("dueDate"), Instant.now())
            );
        }

        return (root, query, cb) ->
                status == null ? null : cb.equal(root.get("status"), status);
    }

    public static Specification<BookLoan> hasType(BookLoanType type) {
        return (root, query, cb) ->
                type == null ? null : cb.equal(root.get("type"), type);
    }

    /** Not returned yet and past the due date (works even if no job flips status to OVERDUE). */
    public static Specification<BookLoan> overdue() {
        return (root, query, cb) -> cb.and(
                root.get("status").in(BookLoanStatus.CHECKED_OUT, BookLoanStatus.OVERDUE),
                cb.isNull(root.get("actualReturnDate")),
                cb.lessThan(root.<Instant>get("dueDate"), Instant.now())
        );
    }

    /**
     * Builds the filter from the search request.
     * ASSUMPTION: BookLoanSearchSpecification is a record/class exposing userId(), bookId(),
     * status(), type() and overdue(). Rename the accessors below to match your DTO.
     */
    public static Specification<BookLoan> from(BookLoanSearchSpecification s) {
        Specification<BookLoan> spec = hasUser(s.userId())
                .and(hasBook(s.bookId()))
                .and(hasStatus(s.status()))
                .and(hasType(s.type()));

        if (Boolean.TRUE.equals(s.overdue())) {
            spec = spec.and(overdue());
        }
        return spec;
    }
}