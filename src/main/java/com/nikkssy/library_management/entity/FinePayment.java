package com.nikkssy.library_management.entity;

import com.nikkssy.library_management.entity.enums.FineSettlementSource;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.ColumnDefault;

import java.math.BigDecimal;

/**
 * One payment, or attempt to pay, towards one fine. Joins fines to payments, so a fine keeps every
 * attempt (Fine.payment only points to the latest) and can be paid in parts.
 * Money taken at the desk has no payment.
 */
@Entity
@Table(
        name = "fine_payments",
        indexes = {
                @Index(name = "idx_fine_payments_fine", columnList = "fine_id"),
                @Index(name = "idx_fine_payments_payment", columnList = "payment_id")
        },
        uniqueConstraints = @UniqueConstraint(
                name = "uk_fine_payments_fine_payment",
                columnNames = {"fine_id", "payment_id"}
        )
)
@Getter
@Setter
@NoArgsConstructor
public class FinePayment extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull(message = "Fine is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fine_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_fine_payments_fine"))
    private Fine fine;

    /** Null when the money was taken at the desk. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "payment_id",
            foreignKey = @ForeignKey(name = "fk_fine_payments_payment"))
    private Payment payment;

    @NotNull(message = "Source is required")
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private FineSettlementSource source;

    /** What this payment is meant to put towards the fine. */
    @NotNull(message = "Amount is required")
    @Positive(message = "Amount must be greater than 0")
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    /** What it actually paid off: 0 until the payment is confirmed. */
    @Column(name = "applied_amount", nullable = false, precision = 10, scale = 2)
    @ColumnDefault("0")
    private BigDecimal appliedAmount = BigDecimal.ZERO;

    /** How much of appliedAmount has been sent back. */
    @Column(name = "refunded_amount", nullable = false, precision = 10, scale = 2)
    @ColumnDefault("0")
    private BigDecimal refundedAmount = BigDecimal.ZERO;

    public FinePayment(Fine fine, Payment payment, FineSettlementSource source, BigDecimal amount) {
        this.fine = fine;
        this.payment = payment;
        this.source = source;
        this.amount = amount;
    }

    public BigDecimal getRefundable() {
        return appliedAmount.subtract(refundedAmount);
    }
}
