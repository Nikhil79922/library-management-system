
package com.nikkssy.library_management.entity;

import com.nikkssy.library_management.entity.enums.PaymentGateways;
import com.nikkssy.library_management.entity.enums.PaymentStatus;
import com.nikkssy.library_management.entity.enums.PaymentType;
import jakarta.persistence.*;
import org.hibernate.annotations.ColumnDefault;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(
        name = "payments",
        indexes = {
                @Index(name = "idx_payment_user_id", columnList = "user_id"),
                @Index(name = "idx_payment_subscription_id", columnList = "subscription_id"),
                @Index(name = "idx_payment_status", columnList = "payment_status"),
                @Index(name = "idx_payment_gateway_payment_id", columnList = "gateway_payment_id"),
                @Index(name = "idx_payment_gateway_payment_link_id", columnList = "gateway_payment_link_id")
        }
)
public class Payment extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "user_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_payment_user")
    )
    private Users user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "subscription_id",
            foreignKey = @ForeignKey(name = "fk_payment_subscription")
    )
    private Subscription subscription;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_type", nullable = false, length = 30)
    private PaymentType paymentType;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_gateway", nullable = false, length = 30)
    private PaymentGateways paymentGateway;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", nullable = false, length = 20)
    private PaymentStatus paymentStatus = PaymentStatus.PENDING;

    @Digits(integer = 10, fraction = 2)
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "transaction_id", nullable = false, unique = true, length = 100)
    private String transactionId;

    @Column(name = "gateway_payment_link_id", length = 150)
    private String gatewayPaymentLinkId;

    @Column(name = "gateway_payment_id", length = 150)
    private String gatewayPaymentId;

    @Size(max = 500, message = "Description cannot exceed 500 characters")
    @Column(length = 500)
    private String description;

    @Size(max = 1000, message = "Failure reason cannot exceed 1000 characters")
    @Column(name = "failure_reason", length = 1000)
    private String failureReason;

    /** Total of the refunds asked for, whether or not the gateway has sent them yet. */
    @Column(name = "refunded_amount", nullable = false, precision = 12, scale = 2)
    @ColumnDefault("0")
    private BigDecimal refundedAmount = BigDecimal.ZERO;

    private Instant initiatedPaymentAt;

    private Instant completedPaymentAt;
}
