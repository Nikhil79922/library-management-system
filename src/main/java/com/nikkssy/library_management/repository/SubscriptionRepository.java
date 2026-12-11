
package com.nikkssy.library_management.repository;

import com.nikkssy.library_management.entity.Subscription;
import com.nikkssy.library_management.entity.enums.PaymentStatus;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.Optional;

public interface SubscriptionRepository extends JpaRepository<Subscription, Long> {

    // Find user's active subscription
    @EntityGraph(attributePaths = {"user", "plan"})
    Optional<Subscription> findByUser_IdAndActiveTrue(Long userId);

    // Check whether user has an active subscription
    boolean existsByUser_IdAndActiveTrue(Long userId);

    // Check whether user has a pending or processing payment
    boolean existsByUser_IdAndPaymentStatusIn(
            Long userId,
            Collection<PaymentStatus> statuses
    );

    // Admin: Get all active subscriptions
    @EntityGraph(attributePaths = {"user", "plan"})
    Page<Subscription> findByActiveTrue(Pageable pageable);

    // Admin: Get all inactive subscriptions
    @EntityGraph(attributePaths = {"user", "plan"})
    Page<Subscription> findByActiveFalse(Pageable pageable);

    // Get user's subscription history
    @EntityGraph(attributePaths = {"user", "plan"})
    Page<Subscription> findByUser_IdOrderByCreatedAtDesc(
            Long userId,
            Pageable pageable
    );

    @Modifying
    @Query("""
            UPDATE Subscription s
            SET s.active = false,
                s.updatedAt = :now
            WHERE s.active = true
              AND s.paymentStatus = :paymentStatus
              AND s.endTime <= :now
            """)
    int deactivateExpiredSubscriptions(
            @Param("paymentStatus") PaymentStatus paymentStatus,
            @Param("now") Instant now
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT s
            FROM Subscription s
            WHERE s.id = :id
            """)
    Optional<Subscription> findByIdForUpdate(Long id);

    /** Releases memberships nobody is paying for any more, so that the member can subscribe again. */
    @Modifying
    @Query("""
            UPDATE Subscription s
               SET s.paymentStatus = com.nikkssy.library_management.entity.enums.PaymentStatus.CANCELLED,
                   s.updatedAt = :now
             WHERE s.paymentStatus = com.nikkssy.library_management.entity.enums.PaymentStatus.PENDING
               AND s.active = false
               AND s.createdAt < :cutoff
               AND NOT EXISTS (SELECT 1 FROM Payment p
                                WHERE p.subscription = s
                                  AND p.paymentStatus IN (
                                      com.nikkssy.library_management.entity.enums.PaymentStatus.PENDING,
                                      com.nikkssy.library_management.entity.enums.PaymentStatus.PROCESSING))
            """)
    int cancelAbandoned(
            @Param("cutoff") Instant cutoff,
            @Param("now") Instant now
    );

    /** Follows a bulk payment update: subscriptions of these payments that are now in the new status. */
    @Modifying
    @Query("""
    update Subscription s
       set s.paymentStatus = :to
     where s.paymentStatus = :from
       and exists (select 1 from Payment p
                    where p.subscription = s
                      and p.paymentStatus = :to
                      and p.id in :paymentIds)
""")
    int syncCancelledSubscriptions(
            @Param("paymentIds") Collection<Long> paymentIds,
            @Param("from") PaymentStatus from,
            @Param("to") PaymentStatus to
    );
}
