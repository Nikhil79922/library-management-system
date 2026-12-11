package com.nikkssy.library_management.services.businessLogic.payment.strategy;


import com.nikkssy.library_management.dto.payment.GatewayRefund;
import com.nikkssy.library_management.dto.payment.PaymentPage;
import com.nikkssy.library_management.dto.payment.RefundCommand;
import com.nikkssy.library_management.dto.payment.request.PaymentVerifyRequest;
import com.nikkssy.library_management.dto.payment.response.PaymentLinkResponse;
import com.nikkssy.library_management.dto.payment.response.PaymentVerificationResult;
import com.nikkssy.library_management.entity.Payment;
import com.nikkssy.library_management.entity.enums.PaymentGateways;

public interface PaymentStrategy {

    PaymentGateways getPaymentMethod();

    PaymentLinkResponse createPayment(Payment payment);

    PaymentVerificationResult verifyPayment(Payment payment, PaymentVerifyRequest request);

    /**
     * Sends money back. Safe to repeat: a refund that was already accepted is found by its refundId
     * and not sent again. One that failed is.
     */
    GatewayRefund refund(RefundCommand command);

    /** How a refund the gateway accepted is getting on. */
    GatewayRefund checkRefund(String gatewayRefundId);

    /** Asks the gateway what became of a payment page. Throws when the gateway can't be reached. */
    PaymentPage lookUp(String paymentLinkId);

    /** Closes the payment page, so that an order we cancelled can't be paid any more. */
    void closePayment(String paymentLinkId);
}