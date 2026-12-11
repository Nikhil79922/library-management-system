package com.nikkssy.library_management.entity;

import com.nikkssy.library_management.entity.enums.RefundMethod;
import com.nikkssy.library_management.entity.enums.RefundStatus;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

/** Money sent back to a member. createdBy is the admin who asked for it, or null when it was automatic. */
@Entity
@Table(
        name = "payment_refunds",
        indexes = {
                @Index(name = "idx_refund_status", columnList = "status"),
                @Index(name = "idx_refund_payment", columnList = "payment_id"),
                @Index(name = "idx_refund_fine", columnList = "fine_id"),
                @Index(name = "idx_refund_user", columnList = "user_id")
        }
)
@Getter
@Setter
@NoArgsConstructor
public class PaymentRefund extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull(message = "User is required")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_refund_user"))
    private Users user;

    /** The online payment the money came from. Null for a desk refund. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "payment_id",
            foreignKey = @ForeignKey(name = "fk_refund_payment"))
    private Payment payment;

    /** Null when a whole payment is returned because there was nothing left to spend it on. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fine_id",
            foreignKey = @ForeignKey(name = "fk_refund_fine"))
    private Fine fine;

    @NotNull(message = "Amount is required")
    @Positive(message = "Amount must be greater than 0")
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @NotNull(message = "Method is required")
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RefundMethod method;

    @NotNull(message = "Status is required")
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RefundStatus status;

    @Size(max = 500, message = "Reason cannot exceed 500 characters")
    @Column(length = 500)
    private String reason;

    @Column(name = "gateway_refund_id", length = 150)
    private String gatewayRefundId;

    @Column(name = "failure_reason", length = 1000)
    private String failureReason;

    @Column(name = "completed_at")
    private Instant completedAt;
}
