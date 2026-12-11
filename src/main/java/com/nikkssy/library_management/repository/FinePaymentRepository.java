package com.nikkssy.library_management.repository;

import com.nikkssy.library_management.entity.FinePayment;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FinePaymentRepository extends JpaRepository<FinePayment, Long> {

    List<FinePayment> findByPayment_IdOrderByFine_Id(Long paymentId);

    /** Newest first. */
    @EntityGraph(attributePaths = {"payment"})
    List<FinePayment> findByFine_IdOrderByIdDesc(Long fineId);
}
