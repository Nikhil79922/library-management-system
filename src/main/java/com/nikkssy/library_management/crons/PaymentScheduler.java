package com.nikkssy.library_management.crons;

import com.nikkssy.library_management.dto.payment.PaymentPage;
import com.nikkssy.library_management.dto.payment.StalePayment;
import com.nikkssy.library_management.entity.enums.PaymentStatus;
import com.nikkssy.library_management.services.businessLogic.payment.resolver.PaymentStrategyResolver;
import com.nikkssy.library_management.services.businessLogic.payment.strategy.PaymentStrategy;
import com.nikkssy.library_management.services.impl.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class PaymentScheduler {

    private static final int BATCH_SIZE = 50;

    private final PaymentService paymentService;
    private final PaymentStrategyResolver paymentStrategyResolver;

    /** Where the last run stopped, so payments that can't be dealt with yet don't hold up the ones after them. */
    private long lastId = 0;

    /**
     * Gives up on payments that were not finished in time, but only once the gateway says nothing was
     * paid: a member may have paid without coming back to the site, and the webhook may have been lost.
     */
    @Scheduled(fixedDelay = 60_000)
    public void cancelStalePayments() {

        List<StalePayment> stale = paymentService.findStalePayments(lastId, BATCH_SIZE);
        lastId = stale.size() < BATCH_SIZE ? 0 : stale.getLast().id();

        long cancelled = stale.stream().filter(this::settle).count();
        if (cancelled > 0) {
            log.info("Cancelled {} stale payments", cancelled);
        }

        int released = paymentService.cancelAbandonedSubscriptions();
        if (released > 0) {
            log.info("Released {} memberships that were never paid for", released);
        }
    }

    /** Returns true when the payment was cancelled. One that fails here is tried again on a later run. */
    private boolean settle(StalePayment payment) {

        PaymentPage.State state;

        try {
            PaymentPage page = lookUp(payment);
            state = page.state();

            if (state == PaymentPage.State.PAID) {
                return confirm(payment, page);
            }

            // An order we give up on must not stay payable. This fails if it was paid just now
            if (state == PaymentPage.State.OPEN) {
                strategyOf(payment).closePayment(payment.gatewayPaymentLinkId());
            }

        } catch (RuntimeException exception) {
            log.warn("Left stale payment {} open for now. {} could not be asked, or would not close it: {}",
                    payment.id(), payment.gateway(), exception.getMessage());
            return false;
        }

        try {
            if (state == PaymentPage.State.SETTLING && payment.status() == PaymentStatus.PENDING) {
                paymentService.markPaymentProcessing(payment.id());
                return false;
            }

            return paymentService.cancelStalePayment(payment.id(), payment.status());

        } catch (RuntimeException exception) {
            log.error("Stale payment {} could not be updated", payment.id(), exception);
            return false;
        }
    }

    private boolean confirm(StalePayment payment, PaymentPage page) {
        try {
            paymentService.confirmStalePayment(payment.id(), page);
            log.info("Stale payment {} turned out to be paid", payment.id());

        } catch (RuntimeException exception) {
            log.error("Payment {} was paid at {} ({}) but could not be confirmed",
                    payment.id(), payment.gateway(), page.gatewayPaymentId(), exception);
        }
        return false;
    }

    private PaymentPage lookUp(StalePayment payment) {
        return payment.gatewayPaymentLinkId() == null
                ? PaymentPage.of(PaymentPage.State.CLOSED)
                : strategyOf(payment).lookUp(payment.gatewayPaymentLinkId());
    }

    private PaymentStrategy strategyOf(StalePayment payment) {
        return paymentStrategyResolver.resolve(payment.gateway());
    }
}
