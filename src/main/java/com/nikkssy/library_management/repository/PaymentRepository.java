
package com.nikkssy.library_management.repository;

import com.nikkssy.library_management.entity.Payment;
import com.nikkssy.library_management.entity.enums.PaymentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.Optional;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByGatewayPaymentId(String gatewayPaymentId);

    boolean existsBySubscription_IdAndPaymentStatusIn(
            Long subscriptionId,
            Collection<PaymentStatus> statuses
    );

    Optional<Payment> findByIdAndUser_Id(Long paymentId, Long userId);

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

}
