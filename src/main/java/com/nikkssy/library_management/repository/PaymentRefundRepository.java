package com.nikkssy.library_management.repository;

import com.nikkssy.library_management.entity.PaymentRefund;
import com.nikkssy.library_management.entity.enums.RefundStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PaymentRefundRepository extends JpaRepository<PaymentRefund, Long> {

    @EntityGraph(attributePaths = {"payment"})
    @Query(value = """
            select r from PaymentRefund r
            where (:status is null or r.status = :status)
            """,
            countQuery = """
            select count(r) from PaymentRefund r
            where (:status is null or r.status = :status)
            """)
    Page<PaymentRefund> search(@Param("status") RefundStatus status, Pageable pageable);

    /** Newest first. */
    @EntityGraph(attributePaths = {"payment"})
    List<PaymentRefund> findByFine_IdOrderByIdDesc(Long fineId);

    @Query("select r.id from PaymentRefund r where r.status = :status order by r.id")
    List<Long> findIdsByStatus(@Param("status") RefundStatus status, Limit limit);

    /** Refunds their gateway accepted, oldest first. */
    @Query("select r.id from PaymentRefund r where r.status = :status and r.gatewayRefundId is not null order by r.id")
    List<Long> findSentIds(@Param("status") RefundStatus status, Limit limit);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from PaymentRefund r where r.id = :id")
    Optional<PaymentRefund> findByIdForUpdate(@Param("id") Long id);

    /** A refund that never heard back from its gateway was cut off part-way, for example by a restart. */
    @Modifying
    @Query("""
            update PaymentRefund r
               set r.status = :to, r.failureReason = :reason, r.updatedAt = :now
             where r.status = :from and r.gatewayRefundId is null and r.updatedAt < :cutoff
            """)
    int failInterrupted(@Param("from") RefundStatus from,
                        @Param("to") RefundStatus to,
                        @Param("reason") String reason,
                        @Param("now") Instant now,
                        @Param("cutoff") Instant cutoff);
}
