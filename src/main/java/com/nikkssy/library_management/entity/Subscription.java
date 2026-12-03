
package com.nikkssy.library_management.entity;

import com.nikkssy.library_management.entity.enums.PaymentStatus;
import jakarta.persistence.*;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(
        name = "subscriptions",
        indexes = {
                @Index(
                        name = "idx_subscription_user_id",
                        columnList = "user_id"
                ),
                @Index(
                        name = "idx_subscription_plan_id",
                        columnList = "plan_id"
                ),
                @Index(
                        name = "idx_subscription_active_end_time",
                        columnList = "is_active, end_time"
                ),
                @Index(
                        name = "idx_subscription_payment_status",
                        columnList = "payment_status"
                )
        }
)
public class Subscription extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "user_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_subscription_user")
    )
    private Users user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "plan_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_subscription_plan")
    )
    private SubscriptionPlan plan;

    // Purchased plan snapshot

    @Column(nullable = false, length = 100)
    private String planName;

    @Column(nullable = false, length = 50)
    private String planCode;

    @Column(nullable = false)
    @Positive
    private Integer durationDays;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false)
    @Positive
    private Integer maxBooksAllowed;

    @Column(nullable = false)
    @Positive
    private Integer maxDaysPerBook;

    // Payment lifecycle

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", nullable = false, length = 20)
    private PaymentStatus paymentStatus = PaymentStatus.PENDING;

    // Subscription lifecycle

    @Column(name = "is_active", nullable = false)
    private boolean active = false;

    @Column(name = "auto_renew", nullable = false)
    private boolean autoRenew = false;

    @Column(name = "start_time")
    private Instant startTime;

    @Column(name = "end_time")
    private Instant endTime;

    private Instant cancelledAt;

    @Column(length = 500)
    private String cancellationReason;

    @Column(length = 1000)
    private String notes;

    // Lifecycle methods

    public boolean isValid() {

        if (!active
                || paymentStatus != PaymentStatus.CONFIRMED
                || startTime == null
                || endTime == null) {
            return false;
        }

        Instant now = Instant.now();

        return !now.isBefore(startTime)
                && now.isBefore(endTime);
    }

    public boolean isExpired() {

        return endTime != null
                && !Instant.now().isBefore(endTime);
    }

    public long getDaysRemaining() {

        if (!isValid()) {
            return 0L;
        }

        return Duration.between(
                Instant.now(),
                endTime
        ).toDays();
    }

    // Copy purchased plan details into subscription snapshot

    public void initializeFromPlan() {

        if (plan == null) {
            throw new IllegalStateException(
                    "Subscription plan is required"
            );
        }

        this.planName = plan.getName();
        this.planCode = plan.getPlanCode();
        this.durationDays = plan.getDurationDays();
        this.price = plan.getPrice();
        this.currency = plan.getCurrency();
        this.maxBooksAllowed = plan.getMaxBooksAllowed();
        this.maxDaysPerBook = plan.getMaxDaysPerBook();

        this.paymentStatus = PaymentStatus.PENDING;
        this.active = false;
        this.autoRenew = false;

        this.startTime = null;
        this.endTime = null;
    }

    // Activate subscription after successful payment confirmation

    public void activate() {

        if (paymentStatus != PaymentStatus.CONFIRMED) {
            throw new IllegalStateException(
                    "Cannot activate subscription before payment confirmation"
            );
        }

        if (active) {
            throw new IllegalStateException(
                    "Subscription is already active"
            );
        }

        if (cancelledAt != null) {
            throw new IllegalStateException(
                    "Cancelled subscription cannot be activated"
            );
        }

        if (durationDays == null || durationDays <= 0) {
            throw new IllegalStateException(
                    "Subscription duration must be greater than zero"
            );
        }

        this.startTime = Instant.now();

        this.endTime = startTime.plus(
                Duration.ofDays(durationDays)
        );

        this.active = true;
    }

    // Cancel subscription

    public void cancel(String reason) {

        if (cancelledAt != null) {
            throw new IllegalStateException(
                    "Subscription is already cancelled"
            );
        }

        this.active = false;
        this.autoRenew = false;
        this.cancelledAt = Instant.now();
        this.cancellationReason = reason;
    }
}
