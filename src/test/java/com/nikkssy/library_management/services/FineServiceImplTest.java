package com.nikkssy.library_management.services;

import com.nikkssy.library_management.dto.users.UserResponse;
import com.nikkssy.library_management.entity.BookLoan;
import com.nikkssy.library_management.entity.Fine;
import com.nikkssy.library_management.entity.FinePayment;
import com.nikkssy.library_management.entity.Payment;
import com.nikkssy.library_management.entity.Users;
import com.nikkssy.library_management.entity.enums.FineSettlementSource;
import com.nikkssy.library_management.entity.enums.FineStatus;
import com.nikkssy.library_management.entity.enums.FineType;
import com.nikkssy.library_management.entity.enums.PaymentStatus;
import com.nikkssy.library_management.exception.ValidationException;
import com.nikkssy.library_management.mapper.FineMapper;
import com.nikkssy.library_management.mapper.RefundMapper;
import com.nikkssy.library_management.repository.FinePaymentRepository;
import com.nikkssy.library_management.repository.FineRepository;
import com.nikkssy.library_management.repository.PaymentRefundRepository;
import com.nikkssy.library_management.repository.UserRepository;
import com.nikkssy.library_management.services.businessLogic.FineServiceImpl;
import com.nikkssy.library_management.services.helper.fines.OverdueFineCalculator;
import com.nikkssy.library_management.services.impl.RefundService;
import com.nikkssy.library_management.services.impl.auth.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FineServiceImplTest {

    @Mock private FineRepository fineRepository;
    @Mock private UserRepository userRepository;
    @Mock private AuthService authService;
    @Mock private FinePaymentRepository finePaymentRepository;
    @Mock private PaymentRefundRepository refundRepository;
    @Mock private RefundService refundService;

    private final Users admin = TestData.user(1);
    private FineServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new FineServiceImpl(
                fineRepository, new FineMapper(), userRepository, authService, finePaymentRepository,
                refundRepository, new RefundMapper(), refundService,
                new OverdueFineCalculator(TestData.properties()), TestData.properties());

        UserResponse current = mock(UserResponse.class);
        lenient().when(current.id()).thenReturn(1L);
        lenient().when(authService.getCurrentUser()).thenReturn(current);
        lenient().when(userRepository.getReferenceById(1L)).thenReturn(admin);
        lenient().when(finePaymentRepository.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    private Fine stored(Fine fine) {
        lenient().when(fineRepository.findByIdForUpdate(fine.getId())).thenReturn(Optional.of(fine));
        return fine;
    }

    private static FinePayment part(Fine fine, Payment payment, String amount) {
        return new FinePayment(fine, payment, FineSettlementSource.ONLINE_PAYMENT, new BigDecimal(amount));
    }

    // ---------- at the desk ----------

    @Test
    void aPartPaymentLeavesTheFineToPay() {
        Fine fine = stored(TestData.fine(5, "120.00"));

        service.payFine(5L, new BigDecimal("50"));

        assertThat(fine.getStatus()).isEqualTo(FineStatus.PENDING);
        assertThat(fine.getOutstanding()).isEqualByComparingTo("70");
        assertThat(fine.getSettledDate()).isNull();
        assertThat(fine.isSettlementValid()).isTrue();
        assertThat(fine.isPaidAmountValid()).isTrue();

        service.payFine(5L, null);

        assertThat(fine.getStatus()).isEqualTo(FineStatus.PAID);
        assertThat(fine.getPaidAmount()).isEqualByComparingTo("120");
        assertThat(fine.getSettledBy()).isSameAs(admin);
        assertThat(fine.isSettlementValid()).isTrue();
    }

    @Test
    void moreThanIsOwedIsRefused() {
        Fine fine = stored(TestData.fine(5, "120.00"));

        assertThatThrownBy(() -> service.payFine(5L, new BigDecimal("120.01")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("120.00");

        assertThat(fine.getPaidAmount()).isEqualByComparingTo("0");
        verify(finePaymentRepository, never()).save(any());
    }

    @Test
    void theDeskWaitsForAnOnlinePayment() {
        Fine fine = stored(TestData.fine(5, "120.00"));
        fine.setPayment(TestData.payment(7, "120.00", PaymentStatus.PROCESSING));

        assertThatThrownBy(() -> service.payFine(5L, null)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> service.waiveFine(5L, "why")).isInstanceOf(ValidationException.class);
    }

    @Test
    void aWaiverRecordsWhoAndWhy() {
        Fine fine = stored(TestData.fine(5, "120.00"));

        service.waiveFine(5L, "  Was in hospital ");

        assertThat(fine.getStatus()).isEqualTo(FineStatus.WAIVED);
        assertThat(fine.getWaiverReason()).isEqualTo("Was in hospital");
        assertThat(fine.getSettledBy()).isSameAs(admin);
    }

    @Test
    void membersDoNotSeeWhoOrWhy() {
        Fine fine = stored(TestData.fine(5, "120.00"));
        service.waiveFine(5L, "Complained loudly");

        var forMember = new FineMapper().toMemberResponse(fine);

        assertThat(forMember.waiverReason()).isNull();
        assertThat(forMember.settledByName()).isNull();
        assertThat(new FineMapper().toResponse(fine).waiverReason()).isEqualTo("Complained loudly");
    }

    // ---------- online ----------

    @Test
    void onePaymentForASingleFineMayCoverPartOfIt() {
        Fine fine = TestData.fine(5, "120.00");
        Payment payment = TestData.payment(7, "40.00", PaymentStatus.PENDING);

        service.attachPayment(List.of(fine), payment);

        ArgumentCaptor<FinePayment> saved = ArgumentCaptor.forClass(FinePayment.class);
        verify(finePaymentRepository).save(saved.capture());
        assertThat(saved.getValue().getAmount()).isEqualByComparingTo("40");
        assertThat(saved.getValue().getAppliedAmount()).isEqualByComparingTo("0");
        assertThat(fine.getPayment()).isSameAs(payment);
    }

    @Test
    void aConfirmedPaymentPaysOffItsFinesOnce() {
        Fine part = TestData.fine(5, "120.00");
        part.setPaidAmount(new BigDecimal("20.00"));
        Fine whole = TestData.fine(6, "30.00");
        Payment payment = TestData.payment(7, "130.00", PaymentStatus.PENDING);

        when(finePaymentRepository.findByPayment_IdOrderByFine_Id(7L))
                .thenReturn(List.of(part(part, payment, "100.00"), part(whole, payment, "30.00")));
        when(fineRepository.findAllByIdForUpdate(List.of(5L, 6L))).thenReturn(List.of(part, whole));

        assertThat(service.settleFinesForPayment(payment)).isEqualByComparingTo("0");
        assertThat(part.getStatus()).isEqualTo(FineStatus.PAID);
        assertThat(whole.getStatus()).isEqualTo(FineStatus.PAID);
        assertThat(part.getSettlementSource()).isEqualTo(FineSettlementSource.ONLINE_PAYMENT);
        assertThat(part.getSettledBy()).isNull();
        assertThat(part.getPaidAmount()).isEqualByComparingTo("120");
    }

    @Test
    void whatAFineNoLongerNeedsIsLeftOver() {
        Fine waived = TestData.fine(5, "120.00");
        stored(waived);
        service.waiveFine(5L, "Book found");
        Payment payment = TestData.payment(7, "120.00", PaymentStatus.CANCELLED);

        when(finePaymentRepository.findByPayment_IdOrderByFine_Id(7L))
                .thenReturn(List.of(part(waived, payment, "120.00")));
        when(fineRepository.findAllByIdForUpdate(List.of(5L))).thenReturn(List.of(waived));

        assertThat(service.settleFinesForPayment(payment)).isEqualByComparingTo("120");
        assertThat(waived.getStatus()).isEqualTo(FineStatus.WAIVED);
        assertThat(waived.getPaidAmount()).isEqualByComparingTo("0");
    }

    @Test
    void aPaymentStartedBeforePartPaymentsExistedStillCounts() {
        Fine fine = TestData.fine(5, "120.00");
        Payment payment = TestData.payment(7, "120.00", PaymentStatus.PENDING);

        when(finePaymentRepository.findByPayment_IdOrderByFine_Id(7L)).thenReturn(List.of());
        when(fineRepository.findByPaymentIdForUpdate(7L)).thenReturn(List.of(fine));

        assertThat(service.settleFinesForPayment(payment)).isEqualByComparingTo("0");
        assertThat(fine.getStatus()).isEqualTo(FineStatus.PAID);
    }

    // ---------- refunds ----------

    @Test
    void onlyASettledFineIsRefunded() {
        Fine fine = stored(TestData.fine(5, "120.00"));

        assertThatThrownBy(() -> service.refundFine(5L, null, "why")).hasMessageContaining("Waive this one first");

        service.payFine(5L, null);
        assertThatThrownBy(() -> service.refundFine(5L, new BigDecimal("121"), "why")).hasMessageContaining("120.00");

        service.refundFine(5L, null, " Charged twice ");
        verify(refundService).refundFine(fine, new BigDecimal("120.00"), "Charged twice");
    }

    @Test
    void aWaivedFineNobodyPaidHasNothingToRefund() {
        stored(TestData.fine(5, "120.00"));
        service.waiveFine(5L, "why");

        assertThatThrownBy(() -> service.refundFine(5L, null, "why")).hasMessageContaining("nothing to refund");
    }

    // ---------- a lost book was found ----------

    private BookLoan lostWith(Fine fine) {
        BookLoan loan = fine.getBookLoan();
        when(fineRepository.findByLoanAndTypeForUpdate(loan.getId(), FineType.LOST)).thenReturn(Optional.of(fine));
        return loan;
    }

    @Test
    void findingABookWaivesTheRestAndReturnsWhatWasPaid() {
        Fine fine = TestData.fine(5, "300.00");
        fine.setPaidAmount(new BigDecimal("100.00"));

        service.reverseLostFine(lostWith(fine), true);

        assertThat(fine.getStatus()).isEqualTo(FineStatus.WAIVED);
        assertThat(fine.getWaiverReason()).isEqualTo("Book found");
        verify(refundService).refundFine(fine, new BigDecimal("100.00"), "Book found");
    }

    @Test
    void findingABookKeepsThePaymentUnlessAsked() {
        Fine fine = TestData.fine(5, "300.00");
        fine.setStatus(FineStatus.PAID);

        service.reverseLostFine(lostWith(fine), false);

        assertThat(fine.getStatus()).isEqualTo(FineStatus.PAID);
        verify(refundService, never()).refundFine(any(), any(), any());
    }
}
