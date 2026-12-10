package com.nikkssy.library_management.entity;

import com.nikkssy.library_management.entity.enums.FineSettlementSource;
import com.nikkssy.library_management.entity.enums.FineStatus;
import com.nikkssy.library_management.entity.enums.FineType;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Check;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(
        name = "fines",
        indexes = {
                @Index(name = "idx_fine_user_status", columnList = "user_id, status"),
                @Index(name = "idx_fine_status", columnList = "status"),
                @Index(name = "idx_fine_book_loan", columnList = "book_loan_id"),
                @Index(name = "idx_fine_payment", columnList = "payment_id")
        },
        uniqueConstraints = @UniqueConstraint(
                name = "uk_fine_loan_type",
                columnNames = {"book_loan_id", "type"}
        )
)
@Check(constraints = "amount > 0")
@Getter
@Setter
@NoArgsConstructor
public class Fine extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull(message = "User is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_fine_user"))
    private Users user;

    @NotNull(message = "Book loan is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "book_loan_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_fine_book_loan"))
    private BookLoan bookLoan;

    @NotNull(message = "Fine type is required")
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private FineType type;

    @NotNull(message = "Amount is required")
    @Positive(message = "Amount must be greater than 0")
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    @NotNull(message = "Fine status is required")
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private FineStatus status = FineStatus.PENDING;

    @Size(max = 500, message = "Reason cannot exceed 500 characters")
    @Column(length = 500)
    private String reason;

    @Column(name = "settled_date")
    private Instant settledDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "settlement_source", length = 20)
    private FineSettlementSource settlementSource;

    /**
     * Latest online payment attempt for this fine.
     * Null when the fine was never paid online.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "payment_id",
            foreignKey = @ForeignKey(name = "fk_fine_payment"))
    private Payment payment;

    @AssertTrue(message = "Settled fines need a settled date and source; pending fines must have neither")
    public boolean isSettlementValid() {
        if (status == null) {
            return true;
        }
        if (status == FineStatus.PENDING) {
            return settledDate == null && settlementSource == null;
        }
        return settledDate != null && settlementSource != null;
    }
}