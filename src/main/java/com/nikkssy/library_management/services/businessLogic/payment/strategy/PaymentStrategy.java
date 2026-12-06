package com.nikkssy.library_management.services.businessLogic.payment.strategy;


import com.nikkssy.library_management.dto.payment.request.PaymentVerifyRequest;
import com.nikkssy.library_management.dto.payment.response.PaymentLinkResponse;
import com.nikkssy.library_management.dto.payment.response.PaymentVerificationResult;
import com.nikkssy.library_management.entity.Payment;
import com.nikkssy.library_management.entity.enums.PaymentGateways;

public interface PaymentStrategy {

    PaymentGateways getPaymentMethod();

    PaymentLinkResponse createPayment(Payment payment);

    PaymentVerificationResult verifyPayment(Payment payment, PaymentVerifyRequest request);
}