package com.nikkssy.library_management.repository;

import com.nikkssy.library_management.entity.Payment;
import com.nikkssy.library_management.entity.enums.PaymentStatus;
import com.nikkssy.library_management.entity.enums.PaymentType;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByGatewayPaymentId(String gatewayPaymentId);

    boolean existsBySubscription_IdAndPaymentStatusIn(
            Long subscriptionId,
            Collection<PaymentStatus> statuses
    );

    Optional<Payment> findByIdAndUser_Id(Long paymentId, Long userId);

    /** Admin listing filtered by payment type (MEMBERSHIP or FINE). */
    Page<Payment> findByPaymentType(PaymentType paymentType, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT p
        FROM Payment p
        WHERE p.transactionId = :transactionId
        """)
    Optional<Payment> findByTransactionIdForUpdate(
            @Param("transactionId") String transactionId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT p
        FROM Payment p
        WHERE p.gatewayPaymentLinkId = :linkId
        """)
    Optional<Payment> findByGatewayPaymentLinkIdForUpdate(
            @Param("linkId") String linkId
    );

    @Modifying
    @Query("""
    update Payment p
       set p.paymentStatus = :to, p.failureReason = :reason
     where p.paymentStatus = :from and p.createdAt < :cutoff
""")
    int cancelStalePayments(
            @Param("from") PaymentStatus from,
            @Param("to") PaymentStatus to,
            @Param("reason") String reason,
            @Param("cutoff") Instant cutoff
    );



}