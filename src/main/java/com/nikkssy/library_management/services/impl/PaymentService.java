package com.nikkssy.library_management.services.impl;

import com.nikkssy.library_management.dto.commonRes.PageResponse;
import com.nikkssy.library_management.dto.fine.request.CreateFinePaymentRequest;
import com.nikkssy.library_management.dto.payment.request.CreatePaymentRequest;
import com.nikkssy.library_management.dto.payment.request.PaymentVerifyRequest;
import com.nikkssy.library_management.dto.payment.response.PaymentOrderResponse;
import com.nikkssy.library_management.dto.payment.response.PaymentResponse;
import com.nikkssy.library_management.dto.payment.response.PaymentVerificationResult;
import com.nikkssy.library_management.entity.enums.PaymentType;
import org.springframework.data.domain.Pageable;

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

    int cancelStalePayments();
}