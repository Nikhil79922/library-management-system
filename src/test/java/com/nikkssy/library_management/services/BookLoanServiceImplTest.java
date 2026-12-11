package com.nikkssy.library_management.services;

import com.nikkssy.library_management.dto.bookLoan.request.FoundBookRequest;
import com.nikkssy.library_management.dto.bookLoan.request.MarkLostRequest;
import com.nikkssy.library_management.dto.bookLoan.request.ReturnBookLoanRequest;
import com.nikkssy.library_management.dto.users.UserResponse;
import com.nikkssy.library_management.entity.BookLoan;
import com.nikkssy.library_management.entity.Subscription;
import com.nikkssy.library_management.entity.enums.BookCondition;
import com.nikkssy.library_management.entity.enums.BookLoanStatus;
import com.nikkssy.library_management.entity.enums.BookLoanType;
import com.nikkssy.library_management.entity.enums.FineType;
import com.nikkssy.library_management.entity.enums.PaymentStatus;
import com.nikkssy.library_management.exception.ValidationException;
import com.nikkssy.library_management.mapper.BookLoanMapper;
import com.nikkssy.library_management.repository.BookLoanRepository;
import com.nikkssy.library_management.repository.BookRepository;
import com.nikkssy.library_management.repository.SubscriptionRepository;
import com.nikkssy.library_management.repository.UserRepository;
import com.nikkssy.library_management.services.businessLogic.BookLoanServiceImpl;
import com.nikkssy.library_management.services.helper.fines.OverdueFineCalculator;
import com.nikkssy.library_management.services.impl.FineService;
import com.nikkssy.library_management.services.impl.auth.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookLoanServiceImplTest {

    private static final BigDecimal CHARGE = new BigDecimal("80.00");

    @Mock private BookLoanRepository bookLoanRepository;
    @Mock private UserRepository userRepository;
    @Mock private BookRepository bookRepository;
    @Mock private SubscriptionRepository subscriptionRepository;
    @Mock private AuthService authService;
    @Mock private FineService fineService;

    private BookLoanServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new BookLoanServiceImpl(
                bookLoanRepository, new BookLoanMapper(new OverdueFineCalculator(TestData.properties())),
                userRepository, bookRepository, subscriptionRepository, authService, fineService,
                TestData.properties());
    }

    private BookLoan stored(BookLoanStatus status, int total, int available) {
        BookLoan loan = TestData.loan(status, total, available);
        when(bookLoanRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(loan));
        lenient().when(bookRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(loan.getBook()));
        return loan;
    }

    private static void assertCopies(BookLoan loan, int total, int available) {
        assertThat(loan.getBook().getTotalCopies()).isEqualTo(total);
        assertThat(loan.getBook().getAvailableCopies()).isEqualTo(available);
    }

    // ---------- coming back ----------

    @Test
    void aGoodCopyGoesBackOnTheShelf() {
        BookLoan loan = stored(BookLoanStatus.OVERDUE, 4, 3);

        service.checkInBook(9L, null);

        assertCopies(loan, 4, 4);
        assertThat(loan.getStatus()).isEqualTo(BookLoanStatus.RETURNED);
        assertThat(loan.getType()).isEqualTo(BookLoanType.RETURN);
        assertThat(loan.isCopyWrittenOff()).isFalse();
    }

    @Test
    void aDamagedCopyComesOffTheTotal() {
        BookLoan loan = stored(BookLoanStatus.CHECKED_OUT, 4, 3);

        service.checkInBook(9L, new ReturnBookLoanRequest(null, BookCondition.DAMAGED, CHARGE));

        assertCopies(loan, 3, 3);
        assertThat(loan.getStatus()).isEqualTo(BookLoanStatus.DAMAGED);
        assertThat(loan.isCopyWrittenOff()).isTrue();
        verify(fineService).recordFine(loan, FineType.DAMAGE, CHARGE, "Book returned damaged");
    }

    @Test
    void theLastCopyCanBeLost() {
        BookLoan loan = stored(BookLoanStatus.CHECKED_OUT, 1, 0);

        service.markAsLost(9L, new MarkLostRequest(CHARGE, null));

        assertCopies(loan, 0, 0);
        assertThat(loan.getStatus()).isEqualTo(BookLoanStatus.LOST);
        assertThat(loan.isCopyWrittenOff()).isTrue();
        assertThat(loan.getBook().isAvailableCopiesValid()).isTrue();
    }

    @Test
    void aCopyAnAdminAlreadyTookOffIsNotTakenOffAgain() {
        BookLoan loan = stored(BookLoanStatus.CHECKED_OUT, 3, 3);

        service.markAsLost(9L, new MarkLostRequest(CHARGE, null));

        assertCopies(loan, 3, 3);
        assertThat(loan.isCopyWrittenOff()).isFalse();
    }

    // ---------- a lost book was found ----------

    @Test
    void aFoundBookUndoesTheLoss() {
        BookLoan loan = stored(BookLoanStatus.CHECKED_OUT, 1, 0);
        service.markAsLost(9L, new MarkLostRequest(CHARGE, null));

        service.markAsFound(9L, new FoundBookRequest(null, null, true, "Under the sofa"));

        assertCopies(loan, 1, 1);
        assertThat(loan.getStatus()).isEqualTo(BookLoanStatus.RETURNED);
        assertThat(loan.getType()).isEqualTo(BookLoanType.RETURN);
        assertThat(loan.isCopyWrittenOff()).isFalse();
        assertThat(loan.getActualReturnDate()).isNotNull();
        assertThat(loan.getNotes()).isEqualTo("[Found] Under the sofa");
        verify(fineService).reverseLostFine(loan, true);
    }

    @Test
    void theReplacementIsOnlyRefundedWhenAsked() {
        BookLoan loan = stored(BookLoanStatus.LOST, 3, 3);

        service.markAsFound(9L, null);

        verify(fineService).reverseLostFine(loan, false);
    }

    @Test
    void aBookFoundDamagedStaysOutOfStock() {
        BookLoan loan = stored(BookLoanStatus.CHECKED_OUT, 4, 3);
        service.markAsLost(9L, new MarkLostRequest(CHARGE, null));

        service.markAsFound(9L, new FoundBookRequest(BookCondition.DAMAGED, CHARGE, false, null));

        assertCopies(loan, 3, 3);
        assertThat(loan.getStatus()).isEqualTo(BookLoanStatus.DAMAGED);
        verify(fineService).recordFine(loan, FineType.DAMAGE, CHARGE, "Lost book found damaged");
        verify(fineService).reverseLostFine(loan, false);
    }

    @Test
    void aBookLostBeforeWriteOffsAddsNothingToTheTotal() {
        BookLoan loan = stored(BookLoanStatus.LOST, 4, 3);

        service.markAsFound(9L, null);

        assertCopies(loan, 4, 4);
    }

    @Test
    void theShelfNeverHoldsMoreThanTheTotal() {
        BookLoan loan = stored(BookLoanStatus.LOST, 4, 4);

        service.markAsFound(9L, null);

        assertCopies(loan, 4, 4);
    }

    @ParameterizedTest
    @EnumSource(value = BookLoanStatus.class, names = "LOST", mode = EnumSource.Mode.EXCLUDE)
    void onlyALostBookCanBeFound(BookLoanStatus status) {
        BookLoan loan = stored(status, 4, 3);

        assertThatThrownBy(() -> service.markAsFound(9L, null)).isInstanceOf(ValidationException.class);

        assertCopies(loan, 4, 3);
        verify(fineService, never()).reverseLostFine(any(), anyBoolean());
    }

    @Test
    void theDamageChargeHasToMatchTheCondition() {
        stored(BookLoanStatus.LOST, 4, 3);

        assertThatThrownBy(() -> service.markAsFound(9L, new FoundBookRequest(BookCondition.GOOD, CHARGE, null, null)))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> service.markAsFound(9L, new FoundBookRequest(BookCondition.DAMAGED, null, null, null)))
                .isInstanceOf(ValidationException.class);
    }

    // ---------- renewing ----------

    @Test
    void renewingIsRecordedOnTheLoan() {
        BookLoan loan = stored(BookLoanStatus.CHECKED_OUT, 4, 3);

        Subscription subscription = new Subscription();
        subscription.setDurationDays(30);
        subscription.setPaymentStatus(PaymentStatus.CONFIRMED);
        subscription.activate();
        when(subscriptionRepository.findByUser_IdAndActiveTrue(2L)).thenReturn(Optional.of(subscription));

        UserResponse current = mock(UserResponse.class);
        when(current.id()).thenReturn(2L);
        when(authService.getCurrentUser()).thenReturn(current);

        service.renewCheckOut(9L);

        assertThat(loan.getType()).isEqualTo(BookLoanType.RENEWAL);
        assertThat(loan.getStatus()).isEqualTo(BookLoanStatus.CHECKED_OUT);
        assertThat(loan.getRenewalCount()).isEqualTo(1);
        assertThat(loan.getDueDate()).isEqualTo(loan.getCheckoutDate().plus(Duration.ofDays(21)));
        assertThat(loan.isDueDateConsistent()).isTrue();
    }
}
