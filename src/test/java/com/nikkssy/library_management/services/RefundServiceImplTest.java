package com.nikkssy.library_management.services;

import com.nikkssy.library_management.dto.payment.GatewayRefund;
import com.nikkssy.library_management.dto.payment.RefundCommand;
import com.nikkssy.library_management.entity.Fine;
import com.nikkssy.library_management.entity.FinePayment;
import com.nikkssy.library_management.entity.Payment;
import com.nikkssy.library_management.entity.PaymentRefund;
import com.nikkssy.library_management.entity.enums.FineSettlementSource;
import com.nikkssy.library_management.entity.enums.FineStatus;
import com.nikkssy.library_management.entity.enums.PaymentGateways;
import com.nikkssy.library_management.entity.enums.PaymentStatus;
import com.nikkssy.library_management.entity.enums.RefundMethod;
import com.nikkssy.library_management.entity.enums.RefundStatus;
import com.nikkssy.library_management.exception.ValidationException;
import com.nikkssy.library_management.mapper.RefundMapper;
import com.nikkssy.library_management.repository.FinePaymentRepository;
import com.nikkssy.library_management.repository.PaymentRefundRepository;
import com.nikkssy.library_management.repository.PaymentRepository;
import com.nikkssy.library_management.services.businessLogic.payment.RefundServiceImpl;
import com.nikkssy.library_management.services.businessLogic.payment.resolver.PaymentStrategyResolver;
import com.nikkssy.library_management.services.businessLogic.payment.strategy.PaymentStrategy;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefundServiceImplTest {

    @Mock private PaymentRefundRepository refundRepository;
    @Mock private FinePaymentRepository finePaymentRepository;
    @Mock private PaymentRepository paymentRepository;
    @Mock private PaymentStrategyResolver resolver;
    @Mock private PaymentStrategy gateway;

    private RefundServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new RefundServiceImpl(
                refundRepository, finePaymentRepository, paymentRepository, resolver, new RefundMapper(),
                new TransactionTemplate(mock(PlatformTransactionManager.class)), mock(EntityManager.class));

        lenient().when(resolver.resolve(PaymentGateways.RAZORPAY)).thenReturn(gateway);
        lenient().when(finePaymentRepository.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    // ---------- splitting a refund over what was paid ----------

    private static FinePayment paid(Fine fine, Payment payment, String amount) {
        FinePayment part = new FinePayment(
                fine, payment,
                payment == null ? FineSettlementSource.ADMIN_DESK : FineSettlementSource.ONLINE_PAYMENT,
                new BigDecimal(amount));
        part.setAppliedAmount(new BigDecimal(amount));
        return part;
    }

    /** 40 paid online, and later 80 at the desk. */
    private Fine paidInParts(Payment payment) {

        Fine fine = TestData.fine(5, "120.00");
        fine.setPaidAmount(new BigDecimal("120.00"));
        fine.setStatus(FineStatus.PAID);

        when(finePaymentRepository.findByFine_IdOrderByIdDesc(5L))
                .thenReturn(List.of(paid(fine, null, "80.00"), paid(fine, payment, "40.00")));
        lenient().when(paymentRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(payment));
        return fine;
    }

    private List<PaymentRefund> savedRefunds(int count) {
        ArgumentCaptor<PaymentRefund> saved = ArgumentCaptor.forClass(PaymentRefund.class);
        verify(refundRepository, times(count)).save(saved.capture());
        return saved.getAllValues();
    }

    @Test
    void theNewestPaymentIsRefundedFirst() {
        Payment payment = TestData.payment(7, "40.00", PaymentStatus.CONFIRMED);
        Fine fine = paidInParts(payment);

        service.refundFine(fine, new BigDecimal("100.00"), "Charged twice");

        assertThat(savedRefunds(2))
                .extracting(PaymentRefund::getMethod, PaymentRefund::getStatus, r -> r.getAmount().intValueExact())
                .containsExactly(
                        tuple(RefundMethod.DESK, RefundStatus.COMPLETED, 80),
                        tuple(RefundMethod.GATEWAY, RefundStatus.PENDING, 20));
        assertThat(fine.getRefundedAmount()).isEqualByComparingTo("100");
        assertThat(fine.getRefundable()).isEqualByComparingTo("20");
        assertThat(payment.getRefundedAmount()).isEqualByComparingTo("20");
    }

    @Test
    void aSecondRefundContinuesWhereTheFirstStopped() {
        Payment payment = TestData.payment(7, "40.00", PaymentStatus.CONFIRMED);
        Fine fine = paidInParts(payment);

        service.refundFine(fine, new BigDecimal("100.00"), "why");
        service.refundFine(fine, new BigDecimal("20.00"), "why");

        assertThat(payment.getRefundedAmount()).isEqualByComparingTo("40");
        assertThat(fine.getRefundable()).isEqualByComparingTo("0");
        assertThatThrownBy(() -> service.refundFine(fine, BigDecimal.ONE, "why"))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void moreThanWasPaidIsRefused() {
        Fine fine = paidInParts(TestData.payment(7, "40.00", PaymentStatus.CONFIRMED));

        assertThatThrownBy(() -> service.refundFine(fine, new BigDecimal("120.01"), "why"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("120.00");
        assertThat(fine.getRefundedAmount()).isEqualByComparingTo("0");
    }

    @Test
    void aPaymentIsNeverRefundedTwice() {
        Payment payment = TestData.payment(7, "40.00", PaymentStatus.CONFIRMED);
        payment.setRefundedAmount(new BigDecimal("30.00"));

        assertThatThrownBy(() -> service.refundPayment(payment, new BigDecimal("10.01"), "why"))
                .isInstanceOf(ValidationException.class);
        verify(refundRepository, never()).save(any());
    }

    @Test
    void aFinePaidBeforePartPaymentsExistedGetsItsMissingRecord() {
        Fine fine = TestData.fine(5, "120.00");
        fine.setStatus(FineStatus.PAID);
        fine.setSettlementSource(FineSettlementSource.ADMIN_DESK);
        when(finePaymentRepository.findByFine_IdOrderByIdDesc(5L)).thenReturn(List.of());

        service.refundFine(fine, new BigDecimal("50.00"), "why");

        ArgumentCaptor<FinePayment> part = ArgumentCaptor.forClass(FinePayment.class);
        verify(finePaymentRepository).save(part.capture());
        assertThat(part.getValue().getAppliedAmount()).isEqualByComparingTo("120");
        assertThat(part.getValue().getRefundedAmount()).isEqualByComparingTo("50");
        assertThat(fine.getPaidAmount()).isEqualByComparingTo("120");
        assertThat(savedRefunds(1).getFirst().getMethod()).isEqualTo(RefundMethod.DESK);
    }

    // ---------- sending queued refunds ----------

    private PaymentRefund queued(RefundStatus status) {

        Payment payment = TestData.payment(7, "40.00", PaymentStatus.CONFIRMED);
        payment.setGatewayPaymentId("pay_7");

        PaymentRefund refund = new PaymentRefund();
        refund.setId(3L);
        refund.setUser(payment.getUser());
        refund.setPayment(payment);
        refund.setAmount(new BigDecimal("20.00"));
        refund.setMethod(RefundMethod.GATEWAY);
        refund.setStatus(status);

        lenient().when(refundRepository.findIdsByStatus(eq(RefundStatus.PENDING), any())).thenReturn(List.of(3L));
        when(refundRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(refund));
        return refund;
    }

    @Test
    void aQueuedRefundIsSent() {
        PaymentRefund refund = queued(RefundStatus.PENDING);
        when(gateway.refund(any())).thenAnswer(call -> {
            // claimed before it is sent, so nothing else picks it up meanwhile
            assertThat(refund.getStatus()).isEqualTo(RefundStatus.PROCESSING);
            return GatewayRefund.done("rfnd_1");
        });

        assertThat(service.processPendingRefunds()).isEqualTo(1);

        verify(gateway).refund(new RefundCommand(3L, "pay_7", new BigDecimal("20.00")));
        assertThat(refund.getStatus()).isEqualTo(RefundStatus.COMPLETED);
        assertThat(refund.getGatewayRefundId()).isEqualTo("rfnd_1");
        assertThat(refund.getCompletedAt()).isNotNull();
    }

    @Test
    void aRefundTheGatewayRefusesWaitsForAnAdmin() {
        PaymentRefund refund = queued(RefundStatus.PENDING);
        when(gateway.refund(any()))
                .thenThrow(new IllegalStateException("Refund failed", new RuntimeException("Not enough balance")));

        assertThat(service.processPendingRefunds()).isZero();

        assertThat(refund.getStatus()).isEqualTo(RefundStatus.FAILED);
        assertThat(refund.getFailureReason()).isEqualTo("Not enough balance");
        assertThat(refund.getCompletedAt()).isNull();

        service.retry(3L);

        assertThat(refund.getStatus()).isEqualTo(RefundStatus.PENDING);
        assertThat(refund.getFailureReason()).isNull();
    }

    @Test
    void aRefundAlreadyTakenIsSkipped() {
        PaymentRefund refund = queued(RefundStatus.PROCESSING);

        assertThat(service.processPendingRefunds()).isZero();

        verify(gateway, never()).refund(any());
        assertThat(refund.getStatus()).isEqualTo(RefundStatus.PROCESSING);
    }

    // ---------- refunds the bank is still working on ----------

    @Test
    void anAcceptedRefundIsFollowedUntilItArrives() {
        PaymentRefund refund = queued(RefundStatus.PENDING);
        when(gateway.refund(any())).thenReturn(GatewayRefund.onItsWay("rfnd_1"));

        assertThat(service.processPendingRefunds()).isZero();
        assertThat(refund.getStatus()).isEqualTo(RefundStatus.PROCESSING);
        assertThat(refund.getGatewayRefundId()).isEqualTo("rfnd_1");

        when(refundRepository.findSentIds(eq(RefundStatus.PROCESSING), any())).thenReturn(List.of(3L));
        when(gateway.checkRefund("rfnd_1"))
                .thenThrow(new IllegalStateException("Gateway is down"))
                .thenReturn(GatewayRefund.onItsWay("rfnd_1"))
                .thenReturn(GatewayRefund.done("rfnd_1"));

        assertThat(service.checkSentRefunds()).isZero();
        assertThat(service.checkSentRefunds()).isZero();
        assertThat(refund.getStatus()).isEqualTo(RefundStatus.PROCESSING);

        assertThat(service.checkSentRefunds()).isEqualTo(1);
        assertThat(refund.getStatus()).isEqualTo(RefundStatus.COMPLETED);
        assertThat(refund.getCompletedAt()).isNotNull();
    }

    @Test
    void aRefundTheBankTurnsDownLaterCanBeRetried() {
        PaymentRefund refund = queued(RefundStatus.PROCESSING);
        refund.setGatewayRefundId("rfnd_1");
        when(refundRepository.findSentIds(eq(RefundStatus.PROCESSING), any())).thenReturn(List.of(3L));
        when(gateway.checkRefund("rfnd_1")).thenReturn(GatewayRefund.failed("rfnd_1", "Account closed"));

        assertThat(service.checkSentRefunds()).isZero();

        assertThat(refund.getStatus()).isEqualTo(RefundStatus.FAILED);
        assertThat(refund.getFailureReason()).isEqualTo("Account closed");
        // so that the new attempt isn't mistaken for this one
        assertThat(refund.getGatewayRefundId()).isNull();
    }

    @Test
    void aFailedRefundSettledByHandIsNeverSentAgain() {
        PaymentRefund refund = queued(RefundStatus.FAILED);

        assertThat(service.markDone(3L).paymentGateway()).isNull();

        assertThat(refund.getStatus()).isEqualTo(RefundStatus.COMPLETED);
        assertThat(refund.getMethod()).isEqualTo(RefundMethod.DESK);
        assertThatThrownBy(() -> service.retry(3L)).isInstanceOf(ValidationException.class);
        assertThat(service.processPendingRefunds()).isZero();
        verify(gateway, never()).refund(any());
    }

    @Test
    void onlyAFailedRefundIsRetried() {
        PaymentRefund refund = new PaymentRefund();
        refund.setStatus(RefundStatus.COMPLETED);
        when(refundRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(refund));

        assertThatThrownBy(() -> service.retry(3L)).isInstanceOf(ValidationException.class);
        assertThat(refund.getStatus()).isEqualTo(RefundStatus.COMPLETED);
    }
}
