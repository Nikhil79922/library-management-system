package com.nikkssy.library_management.services.businessLogic.payment;

import com.nikkssy.library_management.dto.commonRes.PageResponse;
import com.nikkssy.library_management.dto.payment.GatewayRefund;
import com.nikkssy.library_management.dto.payment.RefundCommand;
import com.nikkssy.library_management.dto.refund.response.RefundResponse;
import com.nikkssy.library_management.entity.Fine;
import com.nikkssy.library_management.entity.FinePayment;
import com.nikkssy.library_management.entity.Payment;
import com.nikkssy.library_management.entity.PaymentRefund;
import com.nikkssy.library_management.entity.enums.FineSettlementSource;
import com.nikkssy.library_management.entity.enums.PaymentGateways;
import com.nikkssy.library_management.entity.enums.RefundMethod;
import com.nikkssy.library_management.entity.enums.RefundStatus;
import com.nikkssy.library_management.exception.NotFoundException;
import com.nikkssy.library_management.exception.ValidationException;
import com.nikkssy.library_management.mapper.RefundMapper;
import com.nikkssy.library_management.repository.FinePaymentRepository;
import com.nikkssy.library_management.repository.PaymentRefundRepository;
import com.nikkssy.library_management.repository.PaymentRepository;
import com.nikkssy.library_management.services.businessLogic.payment.resolver.PaymentStrategyResolver;
import com.nikkssy.library_management.services.impl.RefundService;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Refunds are queued in the same transaction as the change that caused them, and sent to the gateway
 * afterwards by a job. A slow or failing gateway therefore never holds database locks, and a refund
 * is never lost: it stays on record as FAILED until an admin deals with it.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RefundServiceImpl implements RefundService {

    private static final int BATCH_SIZE = 20;
    private static final int CHECK_SIZE = 100;
    private static final int MAX_FAILURE_LENGTH = 1000;
    private static final Duration INTERRUPTED_AFTER = Duration.ofMinutes(10);
    private static final String INTERRUPTED = "Interrupted before the gateway answered";

    private static final Set<String> ALLOWED_SORT_FIELDS =
            Set.of("id", "amount", "status", "createdAt", "completedAt");

    private final PaymentRefundRepository refundRepository;
    private final FinePaymentRepository finePaymentRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentStrategyResolver paymentStrategyResolver;
    private final RefundMapper refundMapper;
    private final TransactionTemplate transactionTemplate;
    private final EntityManager entityManager;


    // =========================================
    // ASKING FOR A REFUND
    // =========================================

    @Override
    @Transactional
    public void refundFine(Fine fine, BigDecimal amount, String reason) {

        BigDecimal remaining = amount;

        for (FinePayment part : paidParts(fine)) {

            BigDecimal refund = part.getRefundable().min(remaining);
            if (refund.signum() <= 0) {
                continue;
            }

            part.setRefundedAmount(part.getRefundedAmount().add(refund));
            remaining = remaining.subtract(refund);

            if (part.getPayment() == null) {
                refundAtDesk(fine, refund, reason);
            } else {
                // Two fines can share a payment, so its total is only changed under its lock
                Payment payment = paymentRepository.findByIdForUpdate(part.getPayment().getId()).orElseThrow();
                // Locking doesn't reread a payment that was already loaded
                entityManager.refresh(payment);
                queue(payment, fine, refund, reason);
            }
        }

        if (remaining.signum() > 0) {
            throw new ValidationException(
                    "Only Rs " + amount.subtract(remaining).toPlainString() + " can be refunded on this fine");
        }

        fine.setRefundedAmount(fine.getRefundedAmount().add(amount));
    }

    @Override
    @Transactional
    public void refundPayment(Payment payment, BigDecimal amount, String reason) {
        queue(payment, null, amount, reason);
    }

    /** Newest first. A fine paid before part payments existed gets the one record it is missing. */
    private List<FinePayment> paidParts(Fine fine) {

        List<FinePayment> parts = finePaymentRepository.findByFine_IdOrderByIdDesc(fine.getId());

        boolean recorded = parts.stream().anyMatch(part -> part.getAppliedAmount().signum() > 0);
        if (recorded || fine.getCollected().signum() == 0) {
            return parts;
        }

        boolean online = fine.getSettlementSource() == FineSettlementSource.ONLINE_PAYMENT && fine.getPayment() != null;

        FinePayment paid = new FinePayment(
                fine,
                online ? fine.getPayment() : null,
                online ? FineSettlementSource.ONLINE_PAYMENT : FineSettlementSource.ADMIN_DESK,
                fine.getCollected()
        );
        paid.setAppliedAmount(fine.getCollected());
        fine.setPaidAmount(fine.getCollected());

        return List.of(finePaymentRepository.save(paid));
    }

    private void refundAtDesk(Fine fine, BigDecimal amount, String reason) {

        PaymentRefund refund = new PaymentRefund();
        refund.setUser(fine.getUser());
        refund.setFine(fine);
        refund.setAmount(amount);
        refund.setMethod(RefundMethod.DESK);
        refund.setStatus(RefundStatus.COMPLETED);
        refund.setReason(reason);
        refund.setCompletedAt(Instant.now());

        refundRepository.save(refund);
    }

    private void queue(Payment payment, Fine fine, BigDecimal amount, String reason) {

        BigDecimal total = payment.getRefundedAmount().add(amount);
        if (total.compareTo(payment.getAmount()) > 0) {
            throw new ValidationException("A refund cannot be more than the payment");
        }
        payment.setRefundedAmount(total);

        PaymentRefund refund = new PaymentRefund();
        refund.setUser(payment.getUser());
        refund.setPayment(payment);
        refund.setFine(fine);
        refund.setAmount(amount);
        refund.setMethod(RefundMethod.GATEWAY);
        refund.setStatus(RefundStatus.PENDING);
        refund.setReason(reason);

        refundRepository.save(refund);

        log.info("Refund of {} queued for transactionId={}", amount, payment.getTransactionId());
    }


    // =========================================
    // ADMIN
    // =========================================

    @Override
    @Transactional(readOnly = true)
    public PageResponse<RefundResponse> getRefunds(RefundStatus status, Pageable pageable) {

        pageable.getSort().forEach(order -> {
            if (!ALLOWED_SORT_FIELDS.contains(order.getProperty())) {
                throw new ValidationException("Invalid sort field: " + order.getProperty());
            }
        });

        return PageResponse.from(refundRepository.search(status, pageable).map(refundMapper::toResponse));
    }

    @Override
    @Transactional
    public RefundResponse retry(Long refundId) {

        PaymentRefund refund = lockFailed(refundId, "retried");

        refund.setStatus(RefundStatus.PENDING);
        refund.setFailureReason(null);

        return refundMapper.toResponse(refund);
    }

    @Override
    @Transactional
    public RefundResponse markDone(Long refundId) {

        PaymentRefund refund = lockFailed(refundId, "marked as done");

        refund.setStatus(RefundStatus.COMPLETED);
        refund.setMethod(RefundMethod.DESK);
        refund.setFailureReason(null);
        refund.setCompletedAt(Instant.now());

        return refundMapper.toResponse(refund);
    }

    private PaymentRefund lockFailed(Long refundId, String action) {

        PaymentRefund refund = refundRepository.findByIdForUpdate(refundId)
                .orElseThrow(() -> new NotFoundException("Refund with id " + refundId + " not found"));

        if (refund.getStatus() != RefundStatus.FAILED) {
            throw new ValidationException(
                    "Only a failed refund can be " + action + ". Current status: " + refund.getStatus());
        }

        return refund;
    }


    // =========================================
    // JOB: SENDING QUEUED REFUNDS
    // =========================================

    private record Claim(PaymentGateways gateway, RefundCommand command) {
    }

    /**
     * Each refund is claimed in its own transaction, sent with no transaction open, and its outcome
     * saved in another. The gateways look the refund up by id before sending, so repeating one that
     * already went through never pays twice.
     */
    @Override
    public int processPendingRefunds() {

        Instant now = Instant.now();
        transactionTemplate.executeWithoutResult(tx -> refundRepository.failInterrupted(
                RefundStatus.PROCESSING, RefundStatus.FAILED, INTERRUPTED, now, now.minus(INTERRUPTED_AFTER)));

        int completed = 0;

        for (Long id : refundRepository.findIdsByStatus(RefundStatus.PENDING, Limit.of(BATCH_SIZE))) {

            Optional<Claim> claim = claim(id);

            if (claim.isPresent() && send(id, claim.get())) {
                completed++;
            }
        }

        return completed;
    }

    private Optional<Claim> claim(Long id) {
        return Optional.ofNullable(transactionTemplate.execute(tx -> {

            PaymentRefund refund = refundRepository.findByIdForUpdate(id).orElse(null);

            if (refund == null || refund.getStatus() != RefundStatus.PENDING) {
                return null;
            }

            refund.setStatus(RefundStatus.PROCESSING);
            Payment payment = refund.getPayment();

            return new Claim(
                    payment.getPaymentGateway(),
                    new RefundCommand(id, payment.getGatewayPaymentId(), refund.getAmount())
            );
        }));
    }

    private boolean send(Long id, Claim claim) {

        GatewayRefund result;

        try {
            result = paymentStrategyResolver.resolve(claim.gateway()).refund(claim.command());

        } catch (Exception exception) {

            log.error("Refund {} failed at {}", id, claim.gateway(), exception);

            update(id, refund -> fail(refund, describe(exception)));
            return false;
        }

        return saveOutcome(id, result);
    }

    private record Sent(PaymentGateways gateway, String gatewayRefundId) {
    }

    /** A gateway can accept a refund and fail it hours later, so it isn't done until the gateway says so. */
    @Override
    public int checkSentRefunds() {

        int completed = 0;

        for (Long id : refundRepository.findSentIds(RefundStatus.PROCESSING, Limit.of(CHECK_SIZE))) {

            Sent sent = transactionTemplate.execute(tx -> refundRepository.findByIdForUpdate(id)
                    .filter(refund -> refund.getStatus() == RefundStatus.PROCESSING)
                    .map(refund -> new Sent(refund.getPayment().getPaymentGateway(), refund.getGatewayRefundId()))
                    .orElse(null));

            if (sent == null) {
                continue;
            }

            try {
                if (saveOutcome(id, paymentStrategyResolver.resolve(sent.gateway()).checkRefund(sent.gatewayRefundId()))) {
                    completed++;
                }
            } catch (RuntimeException exception) {
                log.warn("Could not check refund {} at {}: {}", id, sent.gateway(), describe(exception));
            }
        }

        return completed;
    }

    /** Saves what the gateway said. Returns whether the money is back with the member. */
    private boolean saveOutcome(Long id, GatewayRefund result) {

        update(id, refund -> {

            switch (result.state()) {

                case ON_ITS_WAY -> {
                    refund.setStatus(RefundStatus.PROCESSING);
                    refund.setGatewayRefundId(result.id());
                }

                case DONE -> {
                    refund.setStatus(RefundStatus.COMPLETED);
                    refund.setGatewayRefundId(result.id());
                    refund.setFailureReason(null);
                    refund.setCompletedAt(Instant.now());
                }

                case FAILED -> fail(refund, result.failureReason());
            }
        });

        log.info("Refund {} is {}. gatewayRefundId={}", id, result.state(), result.id());
        return result.state() == GatewayRefund.State.DONE;
    }

    private void fail(PaymentRefund refund, String reason) {
        refund.setStatus(RefundStatus.FAILED);
        refund.setFailureReason(reason);
        refund.setGatewayRefundId(null);
    }

    /** One that is already completed stays that way, whatever a slow gateway call says afterwards. */
    private void update(Long id, Consumer<PaymentRefund> change) {
        transactionTemplate.executeWithoutResult(tx ->
                refundRepository.findByIdForUpdate(id)
                        .filter(refund -> refund.getStatus() != RefundStatus.COMPLETED)
                        .ifPresent(change));
    }

    private String describe(Exception exception) {

        Throwable cause = exception.getCause() != null ? exception.getCause() : exception;
        String message = cause.getMessage() != null ? cause.getMessage() : cause.getClass().getSimpleName();

        return message.length() > MAX_FAILURE_LENGTH ? message.substring(0, MAX_FAILURE_LENGTH) : message;
    }
}
