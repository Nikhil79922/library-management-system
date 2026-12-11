package com.nikkssy.library_management.services.impl;

import com.nikkssy.library_management.dto.commonRes.PageResponse;
import com.nikkssy.library_management.dto.fine.request.CreateFinePaymentRequest;
import com.nikkssy.library_management.dto.payment.PaymentPage;
import com.nikkssy.library_management.dto.payment.StalePayment;
import com.nikkssy.library_management.dto.payment.request.CreatePaymentRequest;
import com.nikkssy.library_management.dto.payment.request.PaymentVerifyRequest;
import com.nikkssy.library_management.dto.payment.response.PaymentOrderResponse;
import com.nikkssy.library_management.dto.payment.response.PaymentResponse;
import com.nikkssy.library_management.dto.payment.response.PaymentVerificationResult;
import com.nikkssy.library_management.entity.enums.PaymentStatus;
import com.nikkssy.library_management.entity.enums.PaymentType;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface PaymentService {

    // ---------- membership ----------

    PaymentOrderResponse createPaymentOrder(CreatePaymentRequest createPaymentRequest, Long subscriptionId);

    // ---------- fines ----------

    PaymentOrderResponse createFinePaymentOrder(CreateFinePaymentRequest request);

    // ---------- shared ----------

    PaymentVerificationResult paymentVerify(PaymentVerifyRequest request);

    /** All payments, any type. */
    PageResponse<PaymentResponse> getAllPayments(Pageable pageable);

    /** Payments filtered by type (null means all types). */
    PageResponse<PaymentResponse> getAllPayments(PaymentType paymentType, Pageable pageable);

    void handleRazorpayWebhook(byte[] payload, String signature);

    void handleStripeWebhook(byte[] payload, String signature);

    // ---------- unfinished payments (called from PaymentScheduler) ----------
    // Each is a transaction of its own, so none is open while the scheduler talks to a gateway.

    /** Payments that should have finished by now, oldest first, starting after the given id. */
    List<StalePayment> findStalePayments(Long afterId, int limit);

    /** For a payment that turned out to be paid. */
    void confirmStalePayment(Long paymentId, PaymentPage page);

    /** For a payment the bank is still settling: it gets the longer timeout. */
    void markPaymentProcessing(Long paymentId);

    /** Gives up on a payment. Returns false, and changes nothing, when it is no longer in the given status. */
    boolean cancelStalePayment(Long paymentId, PaymentStatus status);

    /** Cancels memberships that were asked for but have no payment under way. Returns how many. */
    int cancelAbandonedSubscriptions();
}