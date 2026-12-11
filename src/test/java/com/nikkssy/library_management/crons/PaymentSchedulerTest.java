package com.nikkssy.library_management.crons;

import com.nikkssy.library_management.dto.payment.PaymentPage;
import com.nikkssy.library_management.dto.payment.StalePayment;
import com.nikkssy.library_management.entity.enums.PaymentGateways;
import com.nikkssy.library_management.entity.enums.PaymentStatus;
import com.nikkssy.library_management.services.businessLogic.payment.resolver.PaymentStrategyResolver;
import com.nikkssy.library_management.services.businessLogic.payment.strategy.PaymentStrategy;
import com.nikkssy.library_management.services.impl.PaymentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.LongStream;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentSchedulerTest {

    private static final PaymentPage PAID = PaymentPage.paid("pay_1", new BigDecimal("120.00"), "INR");

    @Mock private PaymentService paymentService;
    @Mock private PaymentStrategyResolver resolver;
    @Mock private PaymentStrategy gateway;

    private PaymentScheduler scheduler;

    @BeforeEach
    void setUp() {
        scheduler = new PaymentScheduler(paymentService, resolver);
        lenient().when(resolver.resolve(PaymentGateways.RAZORPAY)).thenReturn(gateway);
    }

    private static StalePayment payment(long id, PaymentStatus status) {
        return new StalePayment(id, PaymentGateways.RAZORPAY, "plink_" + id, status);
    }

    private static StalePayment pending(long id) {
        return payment(id, PaymentStatus.PENDING);
    }

    private void run(StalePayment... stale) {
        when(paymentService.findStalePayments(0L, 50)).thenReturn(List.of(stale));
        scheduler.cancelStalePayments();
    }

    private void gatewaySays(long id, PaymentPage.State state) {
        when(gateway.lookUp("plink_" + id)).thenReturn(PaymentPage.of(state));
    }

    private void verifyNotCancelled() {
        verify(paymentService, never()).cancelStalePayment(anyLong(), any());
    }

    @Test
    void aPaymentWithNoPageIsCancelled() {
        run(new StalePayment(1L, PaymentGateways.RAZORPAY, null, PaymentStatus.PENDING));

        verify(paymentService).cancelStalePayment(1L, PaymentStatus.PENDING);
        verify(gateway, never()).lookUp(any());
    }

    @Test
    void aPaymentThatCanNoLongerBePaidIsCancelled() {
        gatewaySays(1, PaymentPage.State.CLOSED);

        run(pending(1));

        verify(paymentService).cancelStalePayment(1L, PaymentStatus.PENDING);
        verify(gateway, never()).closePayment(any());
    }

    @Test
    void aPaymentThatWasPaidIsConfirmed() {
        when(gateway.lookUp("plink_1")).thenReturn(PAID);

        run(pending(1));

        verify(paymentService).confirmStalePayment(1L, PAID);
        verifyNotCancelled();
    }

    @Test
    void anOpenPageIsClosedFirst() {
        gatewaySays(1, PaymentPage.State.OPEN);

        run(pending(1));

        InOrder order = inOrder(gateway, paymentService);
        order.verify(gateway).closePayment("plink_1");
        order.verify(paymentService).cancelStalePayment(1L, PaymentStatus.PENDING);
    }

    @Test
    void aPageThatWillNotCloseIsLeftForTheNextRun() {
        gatewaySays(1, PaymentPage.State.OPEN);
        gatewaySays(2, PaymentPage.State.CLOSED);
        doThrow(new IllegalStateException("paid just now")).when(gateway).closePayment("plink_1");

        run(pending(1), pending(2));

        verify(paymentService, never()).cancelStalePayment(eq(1L), any());
        verify(paymentService).cancelStalePayment(2L, PaymentStatus.PENDING);
    }

    @Test
    void aPaymentIsLeftAloneWhenTheGatewayCannotBeAsked() {
        when(gateway.lookUp("plink_1")).thenThrow(new IllegalStateException("timeout"));
        gatewaySays(2, PaymentPage.State.CLOSED);

        run(pending(1), pending(2));

        verify(paymentService, never()).cancelStalePayment(eq(1L), any());
        verify(paymentService).cancelStalePayment(2L, PaymentStatus.PENDING);
    }

    @Test
    void aPaymentTheBankIsSettlingIsKept() {
        gatewaySays(1, PaymentPage.State.SETTLING);

        run(pending(1));

        verify(paymentService).markPaymentProcessing(1L);
        verifyNotCancelled();
    }

    @Test
    void aPaymentTheBankNeverSettledIsCancelled() {
        gatewaySays(1, PaymentPage.State.SETTLING);

        run(payment(1, PaymentStatus.PROCESSING));

        verify(paymentService).cancelStalePayment(1L, PaymentStatus.PROCESSING);
    }

    @Test
    void aPaidPaymentThatCannotBeConfirmedStaysOpen() {
        when(gateway.lookUp("plink_1")).thenReturn(PAID);
        gatewaySays(2, PaymentPage.State.CLOSED);
        doThrow(new IllegalStateException("amount mismatch")).when(paymentService).confirmStalePayment(1L, PAID);

        run(pending(1), pending(2));

        verify(paymentService, never()).cancelStalePayment(eq(1L), any());
        verify(paymentService).cancelStalePayment(2L, PaymentStatus.PENDING);
    }

    @Test
    void oneThatCannotBeSavedDoesNotStopTheRest() {
        gatewaySays(1, PaymentPage.State.CLOSED);
        gatewaySays(2, PaymentPage.State.CLOSED);
        when(paymentService.cancelStalePayment(1L, PaymentStatus.PENDING)).thenThrow(new IllegalStateException("locked"));

        run(pending(1), pending(2));

        verify(paymentService).cancelStalePayment(2L, PaymentStatus.PENDING);
        verify(paymentService).cancelAbandonedSubscriptions();
    }

    @Test
    void aFullBatchIsFollowedByTheNextOne() {
        when(gateway.lookUp(any())).thenThrow(new IllegalStateException("timeout"));
        List<StalePayment> full = LongStream.rangeClosed(1, 50).mapToObj(PaymentSchedulerTest::pending).toList();
        when(paymentService.findStalePayments(0L, 50)).thenReturn(full);
        when(paymentService.findStalePayments(50L, 50)).thenReturn(List.of(pending(51)));

        scheduler.cancelStalePayments();
        scheduler.cancelStalePayments();
        scheduler.cancelStalePayments();

        verify(paymentService, times(2)).findStalePayments(0L, 50);
        verify(paymentService, times(1)).findStalePayments(50L, 50);
        verify(paymentService, times(3)).findStalePayments(anyLong(), anyInt());
    }
}
