package com.nikkssy.library_management.services.impl;

import com.nikkssy.library_management.dto.commonRes.PageResponse;
import com.nikkssy.library_management.dto.payment.request.CreatePaymentRequest;
import com.nikkssy.library_management.dto.payment.request.PaymentVerifyRequest;
import com.nikkssy.library_management.dto.payment.response.PaymentOrderResponse;
import com.nikkssy.library_management.dto.payment.response.PaymentResponse;
import com.nikkssy.library_management.dto.payment.response.PaymentVerificationResult;
import org.springframework.data.domain.Pageable;

public interface PaymentService {

    PaymentOrderResponse createPaymentOrder(
            CreatePaymentRequest request,
            Long subscriptionId
    );

    PaymentVerificationResult paymentVerify(
            PaymentVerifyRequest paymentVerifyRequest
    );

    PageResponse<PaymentResponse> getAllPayments(Pageable pageable);

    void handleRazorpayWebhook(byte[] payload, String signature);

    void handleStripeWebhook(byte[] payload, String signature);

    int cancelStalePayments();
}