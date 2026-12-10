
package com.nikkssy.library_management.specification;

import com.nikkssy.library_management.dto.bookLoan.request.BookLoanSearchSpecification;
import com.nikkssy.library_management.entity.BookLoan;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Component
public class BookLoanSpecification {

    public Specification<BookLoan> getBookLoanSpecification(
            BookLoanSearchSpecification filter
    ) {

        return (root, query, cb) -> {

            List<Predicate> predicates = new ArrayList<>();

            if (filter == null) {
                return cb.conjunction();
            }

            // Global search: Book title OR User username
            if (filter.search() != null && !filter.search().isBlank()) {

                String searchTerm =
                        "%" + filter.search().trim().toLowerCase() + "%";

                Predicate bookTitle = cb.like(
                        cb.lower(root.get("book").get("title")),
                        searchTerm
                );

                Predicate username = cb.like(
                        cb.lower(root.get("user").get("username")),
                        searchTerm
                );

                predicates.add(cb.or(bookTitle, username));
            }

            // User ID
            if (filter.userId() != null) {
                predicates.add(
                        cb.equal(
                                root.get("user").get("id"),
                                filter.userId()
                        )
                );
            }

            // Book ID
            if (filter.bookId() != null) {
                predicates.add(
                        cb.equal(
                                root.get("book").get("id"),
                                filter.bookId()
                        )
                );
            }

            // Loan status
            if (filter.status() != null) {
                predicates.add(
                        cb.equal(
                                root.get("status"),
                                filter.status()
                        )
                );
            }

            // Loan type
            if (filter.type() != null) {
                predicates.add(
                        cb.equal(
                                root.get("type"),
                                filter.type()
                        )
                );
            }

            // Checkout date from
            if (filter.checkoutDateFrom() != null) {
                predicates.add(
                        cb.greaterThanOrEqualTo(
                                root.get("checkoutDate"),
                                filter.checkoutDateFrom()
                        )
                );
            }

            // Checkout date to
            if (filter.checkoutDateTo() != null) {
                predicates.add(
                        cb.lessThanOrEqualTo(
                                root.get("checkoutDate"),
                                filter.checkoutDateTo()
                        )
                );
            }

            // Due date from
            if (filter.dueDateFrom() != null) {
                predicates.add(
                        cb.greaterThanOrEqualTo(
                                root.get("dueDate"),
                                filter.dueDateFrom()
                        )
                );
            }

            // Due date to
            if (filter.dueDateTo() != null) {
                predicates.add(
                        cb.lessThanOrEqualTo(
                                root.get("dueDate"),
                                filter.dueDateTo()
                        )
                );
            }

            // Overdue filter
            if (filter.overdue() != null) {

                Instant now = Instant.now();

                if (filter.overdue()) {

                    predicates.add(
                            cb.isNull(root.get("actualReturnDate"))
                    );

                    predicates.add(
                            cb.lessThan(
                                    root.get("dueDate"),
                                    now
                            )
                    );

                } else {

                    Predicate returned = cb.isNotNull(
                            root.get("actualReturnDate")
                    );

                    Predicate notYetOverdue = cb.greaterThanOrEqualTo(
                            root.get("dueDate"),
                            now
                    );

                    predicates.add(
                            cb.or(returned, notYetOverdue)
                    );
                }
            }

            return cb.and(
                    predicates.toArray(new Predicate[0])
            );
        };
    }
}
