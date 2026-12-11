package com.nikkssy.library_management.mapper;

import com.nikkssy.library_management.dto.refund.response.RefundResponse;
import com.nikkssy.library_management.entity.Payment;
import com.nikkssy.library_management.entity.PaymentRefund;
import com.nikkssy.library_management.entity.enums.RefundMethod;
import org.springframework.stereotype.Component;

@Component
public class RefundMapper {

    // Desk refunds are always in rupees, like the fines they are for
    private static final String DESK_CURRENCY = "INR";

    /** Everything, for admins. */
    public RefundResponse toResponse(PaymentRefund refund) {
        return build(refund, refund.getReason(), refund.getFailureReason());
    }

    /** For the member: without the admin's reason or the gateway's error. */
    public RefundResponse toMemberResponse(PaymentRefund refund) {
        return build(refund, null, null);
    }

    private RefundResponse build(PaymentRefund refund, String reason, String failureReason) {

        Payment payment = refund.getPayment();

        return new RefundResponse(
                refund.getId(),
                refund.getUser().getId(),
                payment != null ? payment.getId() : null,
                refund.getFine() != null ? refund.getFine().getId() : null,
                refund.getAmount(),
                payment != null ? payment.getCurrency() : DESK_CURRENCY,
                refund.getMethod(),
                refund.getStatus(),
                // A failed one that was settled by hand didn't go through the gateway
                refund.getMethod() == RefundMethod.GATEWAY && payment != null ? payment.getPaymentGateway() : null,
                reason,
                failureReason,
                refund.getGatewayRefundId(),
                refund.getCreatedAt(),
                refund.getCompletedAt()
        );
    }
}
