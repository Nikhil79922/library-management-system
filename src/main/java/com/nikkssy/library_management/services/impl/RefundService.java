package com.nikkssy.library_management.services.impl;

import com.nikkssy.library_management.dto.commonRes.PageResponse;
import com.nikkssy.library_management.dto.refund.response.RefundResponse;
import com.nikkssy.library_management.entity.Fine;
import com.nikkssy.library_management.entity.Payment;
import com.nikkssy.library_management.entity.enums.RefundStatus;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;

public interface RefundService {

    // ---------- internal: called inside the caller's transaction ----------

    /**
     * Returns part of what was paid for a fine, newest payment first. Desk money is recorded as
     * handed back; online money is queued for the refund job. The caller holds the fine's lock and
     * has checked the amount.
     */
    void refundFine(Fine fine, BigDecimal amount, String reason);

    /** Queues a refund of money that was not spent on anything. The caller holds the payment's lock. */
    void refundPayment(Payment payment, BigDecimal amount, String reason);

    // ---------- admin ----------

    PageResponse<RefundResponse> getRefunds(RefundStatus status, Pageable pageable);

    /** Queues a FAILED refund again. */
    RefundResponse retry(Long refundId);

    /** Closes a FAILED refund whose money was sent back some other way. */
    RefundResponse markDone(Long refundId);

    // ---------- job ----------

    /** Sends queued refunds to their gateways. Returns how many were completed. */
    int processPendingRefunds();

    /** Follows up the refunds a gateway accepted but hadn't finished. Returns how many now are. */
    int checkSentRefunds();
}
