package com.nikkssy.library_management.services.impl;

import com.nikkssy.library_management.dto.commonRes.PageResponse;
import com.nikkssy.library_management.dto.fine.response.FineHistoryResponse;
import com.nikkssy.library_management.dto.fine.response.FinePolicyResponse;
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

    /** Links the fines to the newly created payment. With one fine, the payment may cover only part of it. */
    void attachPayment(List<Fine> fines, Payment payment);

    /**
     * Puts a CONFIRMED payment towards the fines linked to it. Safe to call twice.
     * Returns what is left over because a fine was settled some other way in the meantime; the
     * caller sends that back.
     */
    BigDecimal settleFinesForPayment(Payment payment);

    // ---------- internal: called by BookLoanServiceImpl (a lost book was found) ----------

    /** Waives what is unpaid of the replacement charge and, if asked, returns what was paid. */
    void reverseLostFine(BookLoan loan, boolean refundPaid);

    // ---------- member ----------

    PageResponse<FineResponse> getMyFines(FineStatus status, Pageable pageable);

    FineSummaryResponse getMyFineSummary();

    FineHistoryResponse getMyFineHistory(Long fineId);

    FinePolicyResponse getPolicy();

    // ---------- admin ----------

    FineResponse getFineById(Long fineId);

    PageResponse<FineResponse> getFines(FineStatus status, Pageable pageable);

    PageResponse<FineResponse> getUserFines(Long userId, FineStatus status, Pageable pageable);

    FineSummaryResponse getUserFineSummary(Long userId);

    List<FineResponse> getLoanFines(Long loanId);

    FineHistoryResponse getFineHistory(Long fineId);

    /** Records money taken at the desk. A null amount pays everything still owed. */
    FineResponse payFine(Long fineId, BigDecimal amount);

    FineResponse waiveFine(Long fineId, String reason);

    /** Returns money to the member. A null amount returns everything they paid. */
    FineResponse refundFine(Long fineId, BigDecimal amount, String reason);
}