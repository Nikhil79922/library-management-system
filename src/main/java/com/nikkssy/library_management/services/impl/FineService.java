package com.nikkssy.library_management.services.impl;

import com.nikkssy.library_management.dto.commonRes.PageResponse;
import com.nikkssy.library_management.dto.fine.response.FineResponse;
import com.nikkssy.library_management.dto.fine.response.FineSummaryResponse;
import com.nikkssy.library_management.entity.BookLoan;
import com.nikkssy.library_management.entity.Fine;
import com.nikkssy.library_management.entity.Payment;
import com.nikkssy.library_management.entity.enums.FineStatus;
import com.nikkssy.library_management.entity.enums.FineType;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public interface FineService {

    // ---------- internal: called by BookLoanServiceImpl inside its transaction ----------

    void recordOverdueFine(BookLoan loan, Instant until);

    void recordFine(BookLoan loan, FineType type, BigDecimal amount, String reason);

    boolean hasPendingFines(Long userId);

    BigDecimal getPendingTotal(Long userId);

    // ---------- internal: called by PaymentServiceImpl (online payment) ----------

    /** Locks and validates the fines a member wants to pay online. */
    List<Fine> lockPayableFines(Long userId, List<Long> fineIds, boolean payAllPending);

    /** Links the fines to the newly created payment. */
    void attachPayment(List<Fine> fines, Payment payment);

    /** Marks the fines linked to a CONFIRMED payment as PAID. Safe to call twice. */
    void settleFinesForPayment(Payment payment);

    // ---------- member ----------

    PageResponse<FineResponse> getMyFines(FineStatus status, Pageable pageable);

    FineSummaryResponse getMyFineSummary();

    // ---------- admin ----------

    FineResponse getFineById(Long fineId);

    PageResponse<FineResponse> getFines(FineStatus status, Pageable pageable);

    PageResponse<FineResponse> getUserFines(Long userId, FineStatus status, Pageable pageable);

    FineSummaryResponse getUserFineSummary(Long userId);

    List<FineResponse> getLoanFines(Long loanId);

    FineResponse payFine(Long fineId);

    FineResponse waiveFine(Long fineId);
}