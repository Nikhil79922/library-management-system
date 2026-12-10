
package com.nikkssy.library_management.entity;

import com.nikkssy.library_management.entity.enums.BookLoanStatus;
import com.nikkssy.library_management.entity.enums.BookLoanType;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Check;

import java.time.Duration;
import java.time.Instant;

@Entity
@Table(
        name = "books_loan",
        indexes = {
                @Index(
                        name = "idx_bookloan_user_id",
                        columnList = "user_id"
                ),
                @Index(
                        name = "idx_bookloan_book_id",
                        columnList = "book_id"
                ),
                @Index(
                        name = "idx_bookloan_status",
                        columnList = "status"
                ),
                @Index(
                        name = "idx_bookloan_due_date",
                        columnList = "due_date"
                ),
                @Index(
                        name = "idx_bookloan_user_status",
                        columnList = "user_id, status"
                )
        }
)
@Check(
        constraints = """
        loan_duration_days BETWEEN 5 AND 50
        AND renewal_count >= 0
        AND max_renewal_count >= 0
        AND renewal_count <= max_renewal_count
        """
)
@Getter
@Setter
@NoArgsConstructor
public class BookLoan extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull(message = "User is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "user_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_bookloan_user")
    )
    private Users user;

    @NotNull(message = "Book is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "book_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_bookloan_book")
    )
    private Book book;

    @NotNull(message = "Loan type is required")
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private BookLoanType type;

    @NotNull(message = "Loan status is required")
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private BookLoanStatus status;

    @NotNull(message = "Checkout date is required")
    @PastOrPresent(message = "Checkout date cannot be in the future")
    @Column(name = "checkout_date", nullable = false)
    private Instant checkoutDate;

    @NotNull(message = "Loan duration is required")
    @Min(5)
    @Max(50)
    @Column(name = "loan_duration_days", nullable = false)
    private Integer loanDurationDays;

    @NotNull(message = "Due date is required")
    @Column(name = "due_date", nullable = false)
    private Instant dueDate;

    @Column(name = "actual_return_date")
    private Instant actualReturnDate;

    @NotNull(message = "Renewal count is required")
    @PositiveOrZero(message = "Renewal count cannot be negative")
    @Column(name = "renewal_count", nullable = false)
    private Integer renewalCount = 0;

    @NotNull(message = "Maximum renewal count is required")
    @PositiveOrZero(message = "Maximum renewal count cannot be negative")
    @Column(name = "max_renewal_count", nullable = false)
    private Integer maxRenewalCount = 0;

    @Size(max = 1000, message = "Notes cannot exceed 1000 characters")
    @Column(length = 1000)
    private String notes;

    @AssertTrue(message = "Due date must be after checkout date")
    public boolean isDueDateValid() {
        if (checkoutDate == null || dueDate == null) {
            return true;
        }
        return dueDate.isAfter(checkoutDate);
    }

    @AssertTrue(message = "Actual return date cannot be before checkout date")
    public boolean isActualReturnDateValid() {
        if (checkoutDate == null || actualReturnDate == null) {
            return true;
        }
        return !actualReturnDate.isBefore(checkoutDate);
    }

    @AssertTrue(message = "Renewal count cannot exceed maximum renewal count")
    public boolean isRenewalCountValid() {
        if (renewalCount == null || maxRenewalCount == null) {
            return true;
        }
        return renewalCount <= maxRenewalCount;
    }

    @AssertTrue(message = "Due date must match the loan duration")
    public boolean isDueDateConsistent() {
        if (checkoutDate == null || dueDate == null || loanDurationDays == null) {
            return true;
        }

        Instant expectedDueDate =
                checkoutDate.plus(Duration.ofDays(loanDurationDays));

        return dueDate.equals(expectedDueDate);
    }

    @Transient
    public boolean isOverdue() {
        return actualReturnDate == null
                && dueDate != null
                && Instant.now().isAfter(dueDate);
    }

    @Transient
    public long getOverdueDays() {
        if (!isOverdue()) {
            return 0;
        }

        return Duration.between(dueDate, Instant.now()).toDays();
    }
}
