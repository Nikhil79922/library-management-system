package com.nikkssy.library_management.mapper;

import com.nikkssy.library_management.dto.Users.UserResponse;
import com.nikkssy.library_management.dto.payment.request.CreatePaymentRequest;
import com.nikkssy.library_management.dto.payment.response.PaymentLinkResponse;
import com.nikkssy.library_management.dto.payment.response.PaymentOrderResponse;
import com.nikkssy.library_management.dto.payment.response.PaymentResponse;
import com.nikkssy.library_management.dto.payment.response.PaymentVerificationResult;
import com.nikkssy.library_management.entity.Payment;
import com.nikkssy.library_management.entity.enums.PaymentStatus;
import com.nikkssy.library_management.entity.Subscription;
import com.nikkssy.library_management.entity.Users;
import com.stripe.model.checkout.Session;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Component
public class PaymentMapper {

    public Payment toEntity(
            CreatePaymentRequest request,
            Users user,
            Subscription subscription
    ) {
        Payment payment = new Payment();

        payment.setUser(user);
        payment.setSubscription(subscription);

        payment.setPaymentType(request.paymentType());
        payment.setPaymentGateway(request.paymentGateway());

        payment.setAmount(subscription.getPrice());
        payment.setCurrency(subscription.getCurrency());

        payment.setTransactionId(
                "TXN-" + UUID.randomUUID()
        );

        payment.setPaymentStatus(PaymentStatus.PENDING);
        payment.setDescription(request.description());
        payment.setInitiatedPaymentAt(Instant.now());

        return payment;
    }

    public PaymentResponse toResponse(
            Payment payment
    ) {
        return new PaymentResponse(
                payment.getId(),
                payment.getUser().getId(),
                payment.getSubscription() != null
                        ? payment.getSubscription().getId()
                        : null,
                payment.getPaymentType(),
                payment.getPaymentGateway(),
                payment.getPaymentStatus(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getTransactionId(),
                payment.getGatewayPaymentId(),
                payment.getDescription(),
                payment.getFailureReason(),
                payment.getInitiatedPaymentAt(),
                payment.getCompletedPaymentAt()
        );
    }

    public PaymentOrderResponse toOrderResponse(
            Payment payment,
            PaymentLinkResponse paymentLinkResponse
    ) {
        return new PaymentOrderResponse(
                payment.getId(),
                payment.getTransactionId(),
                payment.getPaymentGateway(),
                payment.getPaymentStatus(),
                payment.getAmount(),
                payment.getCurrency(),
                paymentLinkResponse.payment_link_url(),
                paymentLinkResponse.payment_link_id()
        );
    }


    public PaymentLinkResponse toLinkRazorPayResponse(com.razorpay.PaymentLink payment) {
        return new PaymentLinkResponse(
                payment.get("short_url"),
                payment.get("id")
        );
    }

    public PaymentLinkResponse toStripePaymentLinkResponse(Session session) {
        return new PaymentLinkResponse(
                session.getUrl(),
                session.getId()
        );
    }

    public PaymentVerificationResult toVerificationResult(
            Payment payment
    ) {
        return new PaymentVerificationResult(
                payment.getPaymentStatus() == PaymentStatus.CONFIRMED,
                payment.getGatewayPaymentId(),
                payment.getGatewayPaymentId(),
                payment.getPaymentStatus(),
                payment.getAmount(),
                payment.getCurrency()
        );
    }
}
