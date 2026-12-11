package com.nikkssy.library_management.services;

import com.nikkssy.library_management.dto.fine.request.CreateFinePaymentRequest;
import com.nikkssy.library_management.dto.payment.PaymentPage;
import com.nikkssy.library_management.dto.payment.StalePayment;
import com.nikkssy.library_management.dto.payment.request.CreatePaymentRequest;
import com.nikkssy.library_management.dto.payment.request.PaymentVerifyRequest;
import com.nikkssy.library_management.dto.payment.response.PaymentLinkResponse;
import com.nikkssy.library_management.dto.payment.response.PaymentVerificationResult;
import com.nikkssy.library_management.dto.users.UserResponse;
import com.nikkssy.library_management.entity.Fine;
import com.nikkssy.library_management.entity.Payment;
import com.nikkssy.library_management.entity.Subscription;
import com.nikkssy.library_management.entity.enums.PaymentGateways;
import com.nikkssy.library_management.entity.enums.PaymentStatus;
import com.nikkssy.library_management.entity.enums.PaymentType;
import com.nikkssy.library_management.exception.ValidationException;
import com.nikkssy.library_management.mapper.PaymentMapper;
import com.nikkssy.library_management.repository.PaymentRepository;
import com.nikkssy.library_management.repository.SubscriptionRepository;
import com.nikkssy.library_management.repository.UserRepository;
import com.nikkssy.library_management.services.businessLogic.payment.PaymentServiceImpl;
import com.nikkssy.library_management.services.businessLogic.payment.resolver.PaymentStrategyResolver;
import com.nikkssy.library_management.services.businessLogic.payment.strategy.PaymentStrategy;
import com.nikkssy.library_management.services.impl.FineService;
import com.nikkssy.library_management.services.impl.RefundService;
import com.nikkssy.library_management.services.impl.auth.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Limit;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceImplTest {

    @Mock private PaymentRepository paymentRepository;
    @Mock private UserRepository userRepository;
    @Mock private SubscriptionRepository subscriptionRepository;
    @Mock private PaymentStrategyResolver resolver;
    @Mock private AuthService authService;
    @Mock private FineService fineService;
    @Mock private RefundService refundService;
    @Mock private PaymentStrategy gateway;

    private PaymentServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new PaymentServiceImpl(
                paymentRepository, userRepository, subscriptionRepository, resolver, new PaymentMapper(),
                authService, null, fineService, refundService, TestData.properties());

        UserResponse current = mock(UserResponse.class);
        lenient().when(current.id()).thenReturn(2L);
        lenient().when(authService.getCurrentUser()).thenReturn(current);
        lenient().when(userRepository.findById(2L)).thenReturn(Optional.of(TestData.user(2)));
        lenient().when(resolver.resolve(PaymentGateways.RAZORPAY)).thenReturn(gateway);
        lenient().when(paymentRepository.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    /** The gateway says the member has paid. */
    private void confirm(Payment payment) {

        when(paymentRepository.findByTransactionIdForUpdate(payment.getTransactionId()))
                .thenReturn(Optional.of(payment));
        lenient().when(gateway.verifyPayment(any(), any())).thenReturn(new PaymentVerificationResult(
                true, "pay_7", "plink_7", PaymentStatus.CONFIRMED, payment.getAmount(), "INR"));

        service.paymentVerify(new PaymentVerifyRequest(payment.getTransactionId(), "pay_7", "token", "plink_7"));
    }

    // ---------- a payment that arrives late ----------

    @Test
    void aCancelledFinePaymentStillCounts() {
        Payment payment = TestData.payment(7, "120.00", PaymentStatus.CANCELLED);
        payment.setFailureReason("Payment was not completed in time");
        when(fineService.settleFinesForPayment(payment)).thenReturn(BigDecimal.ZERO);

        confirm(payment);

        assertThat(payment.getPaymentStatus()).isEqualTo(PaymentStatus.CONFIRMED);
        assertThat(payment.getGatewayPaymentId()).isEqualTo("pay_7");
        assertThat(payment.getFailureReason()).isNull();
        verify(refundService, never()).refundPayment(any(), any(), any());
    }

    @Test
    void whatTheFinesNoLongerNeedIsSentBack() {
        Payment payment = TestData.payment(7, "120.00", PaymentStatus.CANCELLED);
        when(fineService.settleFinesForPayment(payment)).thenReturn(new BigDecimal("80.00"));

        confirm(payment);

        assertThat(payment.getPaymentStatus()).isEqualTo(PaymentStatus.CONFIRMED);
        verify(refundService).refundPayment(payment, new BigDecimal("80.00"), "Fine was already settled");
    }

    @Test
    void confirmingTwiceChangesNothing() {
        Payment payment = TestData.payment(7, "120.00", PaymentStatus.PENDING);
        when(fineService.settleFinesForPayment(payment)).thenReturn(BigDecimal.ZERO);

        confirm(payment);
        Instant completed = payment.getCompletedPaymentAt();
        confirm(payment);

        verify(fineService, times(1)).settleFinesForPayment(payment);
        assertThat(payment.getCompletedPaymentAt()).isEqualTo(completed);
    }

    private Payment membership(PaymentStatus status) {

        Subscription subscription = new Subscription();
        subscription.setId(4L);
        subscription.setUser(TestData.user(2));
        subscription.setDurationDays(30);
        subscription.setPaymentStatus(status);

        Payment payment = TestData.payment(7, "499.00", status);
        payment.setPaymentType(PaymentType.MEMBERSHIP);
        payment.setSubscription(subscription);

        when(subscriptionRepository.findByIdForUpdate(4L)).thenReturn(Optional.of(subscription));
        return payment;
    }

    @Test
    void aMembershipPaidLateStarts() {
        Payment payment = membership(PaymentStatus.CANCELLED);

        confirm(payment);

        assertThat(payment.getSubscription().isValid()).isTrue();
        verify(refundService, never()).refundPayment(any(), any(), any());
        verify(fineService, never()).settleFinesForPayment(any());
    }

    @Test
    void aMembershipPaidLateIsRefundedWhenTheMemberHasAnother() {
        Payment payment = membership(PaymentStatus.CANCELLED);
        when(subscriptionRepository.existsByUser_IdAndActiveTrue(2L)).thenReturn(true);

        confirm(payment);

        assertThat(payment.getPaymentStatus()).isEqualTo(PaymentStatus.CONFIRMED);
        assertThat(payment.getSubscription().isActive()).isFalse();
        verify(refundService).refundPayment(payment, new BigDecimal("499.00"), "Membership could not be started");
    }

    @Test
    void aMembershipThatCannotStartDoesNotBlockTheNextOne() {
        Payment payment = membership(PaymentStatus.PENDING);
        payment.getSubscription().setCancelledAt(Instant.now());

        confirm(payment);

        assertThat(payment.getSubscription().getPaymentStatus()).isEqualTo(PaymentStatus.CANCELLED);
        verify(refundService).refundPayment(payment, new BigDecimal("499.00"), "Membership could not be started");
    }

    @Test
    void aSecondPaymentForTheSameMembershipIsRefunded() {
        Payment payment = membership(PaymentStatus.CANCELLED);
        Subscription subscription = payment.getSubscription();
        subscription.setPaymentStatus(PaymentStatus.CONFIRMED);
        subscription.activate();

        confirm(payment);

        assertThat(subscription.isValid()).isTrue();
        verify(refundService).refundPayment(payment, new BigDecimal("499.00"), "Membership was already paid for");
    }

    // ---------- paying part of a fine ----------

    private Payment order(String amount, Fine... fines) {

        when(fineService.lockPayableFines(eq(2L), any(), eq(false))).thenReturn(List.of(fines));
        lenient().when(gateway.createPayment(any())).thenReturn(new PaymentLinkResponse("https://pay", "plink_7"));

        service.createFinePaymentOrder(new CreateFinePaymentRequest(
                PaymentGateways.RAZORPAY,
                Arrays.stream(fines).map(Fine::getId).toList(),
                null,
                amount == null ? null : new BigDecimal(amount)));

        ArgumentCaptor<Payment> saved = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).save(saved.capture());
        return saved.getValue();
    }

    @Test
    void withNoAmountEveryFineIsPaidOff() {
        Fine part = TestData.fine(5, "120.00");
        part.setPaidAmount(new BigDecimal("20.00"));

        assertThat(order(null, part, TestData.fine(6, "30.00")).getAmount()).isEqualByComparingTo("130");
    }

    @Test
    void partOfASingleFineMayBePaid() {
        assertThat(order("40", TestData.fine(5, "120.00")).getAmount()).isEqualByComparingTo("40");
    }

    @Test
    void aPartPaymentMayLeaveExactlyOneRupee() {
        assertThat(order("119", TestData.fine(5, "120.00")).getAmount()).isEqualByComparingTo("119");
    }

    @Test
    void aPartPaymentThatCannotWorkIsRefused() {
        Fine fine = TestData.fine(5, "120.00");

        assertThatThrownBy(() -> order("120.01", fine))
                .isInstanceOf(ValidationException.class).hasMessageContaining("120.00");
        assertThatThrownBy(() -> order("119.50", fine))
                .isInstanceOf(ValidationException.class).hasMessageContaining("at least Rs 1");
        assertThatThrownBy(() -> order("40", fine, TestData.fine(6, "30.00")))
                .isInstanceOf(ValidationException.class).hasMessageContaining("single fine");

        verify(paymentRepository, never()).save(any());
        verify(gateway, never()).createPayment(any());
    }

    // ---------- payments that were never finished ----------

    @Test
    void aPaymentTheBankIsStillSettlingGetsLonger() {
        StalePayment stale = new StalePayment(7L, PaymentGateways.RAZORPAY, "plink_7", PaymentStatus.PENDING);
        ArgumentCaptor<Instant> pending = ArgumentCaptor.forClass(Instant.class);
        ArgumentCaptor<Instant> processing = ArgumentCaptor.forClass(Instant.class);
        when(paymentRepository.findStale(eq(3L), pending.capture(), processing.capture(), eq(Limit.of(50))))
                .thenReturn(List.of(stale));

        assertThat(service.findStalePayments(3L, 50)).containsExactly(stale);

        Instant now = Instant.now();
        assertThat(pending.getValue()).isCloseTo(now.minus(Duration.ofMinutes(30)), within(10, ChronoUnit.SECONDS));
        assertThat(processing.getValue()).isCloseTo(now.minus(Duration.ofHours(24)), within(10, ChronoUnit.SECONDS));
    }

    @Test
    void cancellingReleasesTheMembership() {
        when(paymentRepository.cancelStalePayments(
                List.of(7L), PaymentStatus.PENDING, PaymentStatus.CANCELLED, "Payment was not completed in time"))
                .thenReturn(1);

        assertThat(service.cancelStalePayment(7L, PaymentStatus.PENDING)).isTrue();

        verify(subscriptionRepository).syncCancelledSubscriptions(
                List.of(7L), PaymentStatus.PENDING, PaymentStatus.CANCELLED);
    }

    @Test
    void aPaymentConfirmedInTheMeantimeIsNotCancelled() {
        when(paymentRepository.cancelStalePayments(any(), any(), any(), any())).thenReturn(0);

        assertThat(service.cancelStalePayment(7L, PaymentStatus.PENDING)).isFalse();

        verify(subscriptionRepository, never()).syncCancelledSubscriptions(any(), any(), any());
    }

    private Payment locked(Payment payment) {
        when(paymentRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(payment));
        return payment;
    }

    @Test
    void aPaymentFoundPaidSettlesItsFines() {
        Payment payment = locked(TestData.payment(7, "120.00", PaymentStatus.PENDING));
        when(fineService.settleFinesForPayment(payment)).thenReturn(BigDecimal.ZERO);

        service.confirmStalePayment(7L, PaymentPage.paid("pay_7", new BigDecimal("120.00"), "INR"));

        assertThat(payment.getPaymentStatus()).isEqualTo(PaymentStatus.CONFIRMED);
        assertThat(payment.getGatewayPaymentId()).isEqualTo("pay_7");
    }

    @Test
    void aPaymentFoundPaidWithTheWrongAmountStaysOpen() {
        Payment payment = locked(TestData.payment(7, "120.00", PaymentStatus.PENDING));

        assertThatThrownBy(() -> service.confirmStalePayment(7L, PaymentPage.paid("pay_7", new BigDecimal("12.00"), "INR")))
                .isInstanceOf(ValidationException.class);

        assertThat(payment.getPaymentStatus()).isEqualTo(PaymentStatus.PENDING);
        verify(fineService, never()).settleFinesForPayment(any());
    }

    @Test
    void anUnpaidMembershipFollowsItsPayment() {
        Payment payment = locked(membership(PaymentStatus.PENDING));

        service.markPaymentProcessing(7L);

        assertThat(payment.getPaymentStatus()).isEqualTo(PaymentStatus.PROCESSING);
        assertThat(payment.getSubscription().getPaymentStatus()).isEqualTo(PaymentStatus.PROCESSING);
    }

    @Test
    void anAbandonedSecondPaymentLeavesAPaidMembershipAlone() {
        Payment payment = locked(membership(PaymentStatus.PENDING));
        Subscription subscription = payment.getSubscription();
        subscription.setPaymentStatus(PaymentStatus.CONFIRMED);
        subscription.activate();

        service.markPaymentProcessing(7L);

        assertThat(payment.getPaymentStatus()).isEqualTo(PaymentStatus.PROCESSING);
        assertThat(subscription.isValid()).isTrue();
    }

    // ---------- starting a membership payment ----------

    private Subscription subscription() {

        Subscription subscription = new Subscription();
        subscription.setId(4L);
        subscription.setUser(TestData.user(2));
        subscription.setPrice(new BigDecimal("499.00"));
        subscription.setCurrency("INR");

        when(subscriptionRepository.findById(4L)).thenReturn(Optional.of(subscription));
        return subscription;
    }

    private void payForMembership() {
        service.createPaymentOrder(
                new CreatePaymentRequest(PaymentType.MEMBERSHIP, PaymentGateways.RAZORPAY, null), 4L);
    }

    @Test
    void aCancelledMembershipCannotBePaidFor() {
        subscription().setCancelledAt(Instant.now());

        assertThatThrownBy(this::payForMembership)
                .isInstanceOf(ValidationException.class).hasMessageContaining("was cancelled");

        verify(gateway, never()).createPayment(any());
    }

    @Test
    void aSecondMembershipCannotBePaidFor() {
        subscription();
        when(subscriptionRepository.existsByUser_IdAndActiveTrue(2L)).thenReturn(true);

        assertThatThrownBy(this::payForMembership)
                .isInstanceOf(ValidationException.class).hasMessageContaining("already have an active");

        verify(gateway, never()).createPayment(any());
    }

    @Test
    void aNewMembershipCanBePaidFor() {
        subscription();
        when(gateway.createPayment(any())).thenReturn(new PaymentLinkResponse("https://pay", "plink_7"));

        payForMembership();

        verify(paymentRepository).save(any());
    }
}
