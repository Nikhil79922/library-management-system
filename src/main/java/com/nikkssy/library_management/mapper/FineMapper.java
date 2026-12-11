package com.nikkssy.library_management.mapper;

import com.nikkssy.library_management.dto.fine.response.FinePaymentResponse;
import com.nikkssy.library_management.dto.fine.response.FineResponse;
import com.nikkssy.library_management.entity.Fine;
import com.nikkssy.library_management.entity.FinePayment;
import com.nikkssy.library_management.entity.Payment;
import com.nikkssy.library_management.entity.Users;
import com.nikkssy.library_management.entity.enums.PaymentStatus;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class FineMapper {

    /** Everything, for admins. */
    public FineResponse toResponse(Fine fine) {
        Users settledBy = fine.getSettledBy();
        return build(
                fine,
                fine.getWaiverReason(),
                settledBy != null ? settledBy.getId() : null,
                settledBy != null ? settledBy.getFullName() : null
        );
    }

    /** For the member who owes it: without which admin settled it, or the admin's reason for waiving it. */
    public FineResponse toMemberResponse(Fine fine) {
        return build(fine, null, null, null);
    }

    private FineResponse build(Fine fine, String waiverReason, Long settledById, String settledByName) {

        Payment payment = fine.getPayment();

        return new FineResponse(
                fine.getId(),
                fine.getUser().getId(),
                fine.getBookLoan().getId(),
                fine.getBookLoan().getBook().getTitle(),
                fine.getType(),
                fine.getAmount(),
                fine.getStatus(),
                fine.getReason(),
                fine.getSettledDate(),
                fine.getSettlementSource(),
                payment != null ? payment.getId() : null,
                payment != null ? payment.getPaymentStatus() : null,
                fine.getCollected(),
                fine.getOutstanding(),
                fine.getRefundedAmount(),
                waiverReason,
                settledById,
                settledByName,
                fine.getCreatedAt()
        );
    }

    // Entity list -> Response DTO list
    public List<FineResponse> toResponseList(List<Fine> fines) {
        return fines.stream()
                .map(this::toResponse)
                .toList();
    }

    public FinePaymentResponse toPaymentResponse(FinePayment finePayment) {

        Payment payment = finePayment.getPayment();

        return new FinePaymentResponse(
                finePayment.getId(),
                payment != null ? payment.getId() : null,
                finePayment.getSource(),
                payment != null ? payment.getPaymentGateway() : null,
                payment != null ? payment.getPaymentStatus() : PaymentStatus.CONFIRMED,
                finePayment.getAmount(),
                finePayment.getAppliedAmount(),
                finePayment.getRefundedAmount(),
                payment != null ? payment.getTransactionId() : null,
                finePayment.getCreatedAt()
        );
    }
}
