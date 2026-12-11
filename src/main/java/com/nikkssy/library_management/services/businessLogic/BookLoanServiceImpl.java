package com.nikkssy.library_management.services.businessLogic;

import com.nikkssy.library_management.config.library.LibraryProperties;
import com.nikkssy.library_management.dto.bookLoan.request.BookLoanSearchSpecification;
import com.nikkssy.library_management.dto.bookLoan.request.CreateBookLoanRequest;
import com.nikkssy.library_management.dto.bookLoan.request.FoundBookRequest;
import com.nikkssy.library_management.dto.bookLoan.request.MarkLostRequest;
import com.nikkssy.library_management.dto.bookLoan.request.ReturnBookLoanRequest;
import com.nikkssy.library_management.dto.bookLoan.response.BookLoanResponse;
import com.nikkssy.library_management.dto.commonRes.PageResponse;
import com.nikkssy.library_management.entity.Book;
import com.nikkssy.library_management.entity.BookLoan;
import com.nikkssy.library_management.entity.Subscription;
import com.nikkssy.library_management.entity.Users;
import com.nikkssy.library_management.entity.enums.BookCondition;
import com.nikkssy.library_management.entity.enums.BookLoanStatus;
import com.nikkssy.library_management.entity.enums.BookLoanType;
import com.nikkssy.library_management.entity.enums.FineType;
import com.nikkssy.library_management.exception.ForbiddenException;
import com.nikkssy.library_management.exception.NotFoundException;
import com.nikkssy.library_management.exception.ValidationException;
import com.nikkssy.library_management.mapper.BookLoanMapper;
import com.nikkssy.library_management.repository.BookLoanRepository;
import com.nikkssy.library_management.repository.BookRepository;
import com.nikkssy.library_management.repository.SubscriptionRepository;
import com.nikkssy.library_management.repository.UserRepository;
import com.nikkssy.library_management.repository.specification.BookLoanSpecifications;
import com.nikkssy.library_management.services.impl.BookLoanService;
import com.nikkssy.library_management.services.impl.FineService;
import com.nikkssy.library_management.services.impl.auth.AuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BookLoanServiceImpl implements BookLoanService {

    private static final int MIN_LOAN_DAYS = 5;
    private static final int MAX_LOAN_DAYS = 50;
    private static final int MAX_NOTES_LENGTH = 1000;

    // Fields clients may sort by. Anything else would cause a 500 from Spring Data.
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "id",
            "checkoutDate",
            "dueDate",
            "actualReturnDate",
            "status",
            "loanDurationDays",
            "renewalCount"
    );

    private final BookLoanRepository bookLoanRepository;
    private final BookLoanMapper bookLoanMapper;
    private final UserRepository userRepository;
    private final BookRepository bookRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final AuthService authService;
    private final FineService fineService;
    private final LibraryProperties properties;


    // =========================================
    // CHECK OUT
    // =========================================

    /** Logged-in member checks out a book for themselves. */
    @Override
    @Transactional
    public BookLoanResponse checkOutBook(CreateBookLoanRequest request) {
        return processCheckout(getCurrentUser(), request);
    }

    /** Check-out on behalf of the given user (staff flow). */
    @Override
    @Transactional
    public BookLoanResponse checkOutBookForUser(Long userId, CreateBookLoanRequest request) {
        return processCheckout(getEnabledUserById(userId), request);
    }

    private BookLoanResponse processCheckout(Users user, CreateBookLoanRequest request) {

        // Fail fast with a 400 instead of hitting the DB CHECK constraint (500)
        Integer durationDays = request.requestedDurationDays();
        validateLoanDuration(durationDays);

        Subscription subs = getUsersActiveSubscriptionById(user.getId());

        if (!subs.isValid()) {
            throw new ForbiddenException("Subscription is not active or has expired");
        }

        if (bookLoanRepository.countOverDueBookLoanByUser(user.getId()) > 0) {
            throw new ForbiddenException(
                    "Overdue books must be returned before a new checkout");
        }

        if (fineService.hasPendingFines(user.getId())) {
            throw new ForbiddenException(
                    "Unpaid fines must be cleared before a new checkout");
        }

        // Row lock on the book so two users cannot take the last copy together
        Book bookDetails = getBookByIdForUpdate(request.bookId());

        if (!Boolean.TRUE.equals(bookDetails.getActive())) {
            throw new ForbiddenException("Book is not active");
        }

        if (bookDetails.getAvailableCopies() <= 0) {
            throw new ForbiddenException("Book is not available");
        }

        if (bookLoanRepository.hasActiveCheckout(user.getId(), bookDetails.getId())) {
            throw new ForbiddenException("Book has already been checked out");
        }

        if (bookLoanRepository.countActiveCheckoutByUser(user.getId()) >= subs.getMaxBooksAllowed()) {
            throw new ForbiddenException(
                    "Book checkout limit for the subscription plan has been reached");
        }

        Instant checkoutDate = Instant.now();
        Instant dueDate = checkoutDate.plus(Duration.ofDays(durationDays));

        BookLoan bookLoan = bookLoanMapper.toEntity(
                request,
                user,
                bookDetails,
                checkoutDate,
                dueDate,
                properties.loans().maxRenewals(),
                BookLoanStatus.CHECKED_OUT
        );

        BookLoan saved = bookLoanRepository.save(bookLoan);

        bookDetails.setAvailableCopies(bookDetails.getAvailableCopies() - 1);

        return bookLoanMapper.toResponse(saved);
    }


    // =========================================
    // CHECK IN (RETURN: GOOD or DAMAGED)
    // =========================================

    /**
     * Admin marks a loan as returned. The request body is optional.
     * GOOD    -> RETURNED, copy goes back to stock.
     * DAMAGED -> DAMAGED, the copy comes off the book's total, a DAMAGE fine is recorded.
     * In both cases an OVERDUE fine is recorded when the book is late.
     */
    @Override
    @Transactional
    public BookLoanResponse checkInBook(Long loanId, ReturnBookLoanRequest request) {

        BookLoan loan = getLoanByIdForUpdate(loanId);
        requireActiveLoan(loan);

        BookCondition condition = (request == null || request.condition() == null)
                ? BookCondition.GOOD
                : request.condition();

        Instant now = Instant.now();

        if (condition == BookCondition.DAMAGED) {

            recordDamage(loan, request.damageFine(), request.notes(), "Book returned damaged");
            writeOffCopy(loan);

        } else {

            rejectDamageCharge(request == null ? null : request.damageFine());

            Book book = getBookByIdForUpdate(loan.getBook().getId());
            book.setAvailableCopies(book.getAvailableCopies() + 1);
            loan.setStatus(BookLoanStatus.RETURNED);
        }

        loan.setType(BookLoanType.RETURN);
        loan.setActualReturnDate(now);
        fineService.recordOverdueFine(loan, now);

        if (request != null) {
            appendNotes(loan, "Return", request.notes());
        }

        return bookLoanMapper.toResponse(loan);
    }


    // =========================================
    // LOST
    // =========================================

    /** Admin reports a loan as lost. The copy comes off the book's total. */
    @Override
    @Transactional
    public BookLoanResponse markAsLost(Long loanId, MarkLostRequest request) {

        BookLoan loan = getLoanByIdForUpdate(loanId);
        requireActiveLoan(loan);

        BigDecimal charge = request.replacementCharge();
        if (charge == null || charge.signum() <= 0) {
            throw new ValidationException(
                    "A replacement charge greater than 0 is required for a lost book");
        }

        Instant now = Instant.now();

        // Overdue fine stops accruing at the moment the book is reported lost
        fineService.recordOverdueFine(loan, now);
        fineService.recordFine(
                loan,
                FineType.LOST,
                charge,
                hasText(request.notes()) ? request.notes().trim() : "Book reported lost"
        );

        loan.setStatus(BookLoanStatus.LOST);
        writeOffCopy(loan);

        appendNotes(loan, "Lost", request.notes());

        return bookLoanMapper.toResponse(loan);
    }


    // =========================================
    // FOUND (a lost book turned up)
    // =========================================

    /**
     * Reverses a lost report. The replacement charge is waived, and what was paid of it can be returned.
     * The overdue fine stays: the book really was late.
     * GOOD    -> RETURNED, the copy goes back to stock.
     * DAMAGED -> DAMAGED, the copy stays written off, a DAMAGE fine is recorded.
     */
    @Override
    @Transactional
    public BookLoanResponse markAsFound(Long loanId, FoundBookRequest request) {

        BookLoan loan = getLoanByIdForUpdate(loanId);

        if (loan.getStatus() != BookLoanStatus.LOST) {
            throw new ValidationException(
                    "Only a lost book can be marked as found. Current status: " + loan.getStatus());
        }

        BookCondition condition = (request == null || request.condition() == null)
                ? BookCondition.GOOD
                : request.condition();

        if (condition == BookCondition.DAMAGED) {

            recordDamage(loan, request.damageFine(), request.notes(), "Lost book found damaged");

        } else {

            rejectDamageCharge(request == null ? null : request.damageFine());
            restoreCopy(loan);
            loan.setStatus(BookLoanStatus.RETURNED);
        }

        loan.setType(BookLoanType.RETURN);
        loan.setActualReturnDate(Instant.now());

        fineService.reverseLostFine(loan, request != null && Boolean.TRUE.equals(request.refundReplacement()));

        if (request != null) {
            appendNotes(loan, "Found", request.notes());
        }

        return bookLoanMapper.toResponse(loan);
    }


    // =========================================
    // RENEW
    // =========================================

    @Override
    @Transactional
    public BookLoanResponse renewCheckOut(Long loanId) {

        Long currentUserId = authService.getCurrentUser().id();

        BookLoan loan = getLoanByIdForUpdate(loanId);

        if (!Objects.equals(loan.getUser().getId(), currentUserId)) {
            throw new ForbiddenException("You are not authorized to renew this loan");
        }

        Subscription subs = getUsersActiveSubscriptionById(currentUserId);
        if (!subs.isValid()) {
            throw new ForbiddenException("Your subscription is not active or has expired");
        }

        if (loan.getStatus() != BookLoanStatus.CHECKED_OUT || loan.isOverdue()) {
            throw new ForbiddenException("Only active, non-overdue loans can be renewed");
        }

        if (fineService.hasPendingFines(currentUserId)) {
            throw new ForbiddenException("Unpaid fines must be cleared before renewing");
        }

        if (loan.getRenewalCount() >= loan.getMaxRenewalCount()) {
            throw new ForbiddenException("Maximum number of renewals reached");
        }

        int newDuration = loan.getLoanDurationDays() + properties.loans().renewalExtensionDays();

        if (newDuration > MAX_LOAN_DAYS) {
            throw new ValidationException(
                    "Renewal would exceed the maximum loan duration of " + MAX_LOAN_DAYS + " days");
        }

        // Entity rule: dueDate must equal checkoutDate + loanDurationDays
        loan.setLoanDurationDays(newDuration);
        loan.setDueDate(loan.getCheckoutDate().plus(Duration.ofDays(newDuration)));
        loan.setRenewalCount(loan.getRenewalCount() + 1);
        loan.setType(BookLoanType.RENEWAL);

        return bookLoanMapper.toResponse(loan);
    }


    // =========================================
    // READS
    // =========================================

    @Override
    public BookLoanResponse getLoanById(Long loanId) {
        BookLoan bookLoan = bookLoanRepository.findById(loanId).orElseThrow(
                () -> new NotFoundException("Book Loan with id " + loanId + " not found")
        );
        return bookLoanMapper.toResponse(bookLoan);
    }

    @Override
    public PageResponse<BookLoanResponse> getMyBookLoans(BookLoanStatus bookLoanStatus, Pageable pageRequest) {

        validateSort(pageRequest);

        Long currentUserId = authService.getCurrentUser().id();

        Page<BookLoanResponse> page = bookLoanRepository
                .findAll(
                        BookLoanSpecifications.hasUser(currentUserId)
                                .and(BookLoanSpecifications.hasStatus(bookLoanStatus)),
                        pageRequest
                )
                .map(bookLoanMapper::toResponse);

        return PageResponse.from(page);
    }

    @Override
    public PageResponse<BookLoanResponse> getBookLoans(
            BookLoanSearchSpecification searchSpecification,
            Pageable pageRequest
    ) {
        validateSort(pageRequest);

        Page<BookLoanResponse> page = bookLoanRepository
                .findAll(BookLoanSpecifications.from(searchSpecification), pageRequest)
                .map(bookLoanMapper::toResponse);

        return PageResponse.from(page);
    }

    @Override
    public PageResponse<BookLoanResponse> getUserBookLoans(
            Long userId,
            BookLoanStatus bookLoanStatus,
            Pageable pageRequest
    ) {
        validateSort(pageRequest);

        if (!userRepository.existsById(userId)) {
            throw new NotFoundException("User not found with id: " + userId);
        }

        Page<BookLoanResponse> page = bookLoanRepository
                .findAll(
                        BookLoanSpecifications.hasUser(userId)
                                .and(BookLoanSpecifications.hasStatus(bookLoanStatus)),
                        pageRequest
                )
                .map(bookLoanMapper::toResponse);

        return PageResponse.from(page);
    }

    @Override
    public PageResponse<BookLoanResponse> getOverdueLoans(Pageable pageRequest) {

        validateSort(pageRequest);

        Page<BookLoanResponse> page = bookLoanRepository
                .findAll(BookLoanSpecifications.overdue(), pageRequest)
                .map(bookLoanMapper::toResponse);

        return PageResponse.from(page);
    }


    // =========================================
    // JOB
    // =========================================

    @Override
    @Transactional
    public int markOverdueLoans() {
        return bookLoanRepository.markOverdue(Instant.now());
    }


    // =========================================
    // RETURN / NOTES HELPERS
    // =========================================

    /** Closes the loan as DAMAGED and charges for it. */
    private void recordDamage(BookLoan loan, BigDecimal charge, String notes, String defaultReason) {

        if (charge == null || charge.signum() <= 0) {
            throw new ValidationException(
                    "A damage charge greater than 0 is required for a damaged book");
        }

        loan.setStatus(BookLoanStatus.DAMAGED);
        fineService.recordFine(
                loan,
                FineType.DAMAGE,
                charge,
                hasText(notes) ? notes.trim() : defaultReason
        );
    }

    /** A damage charge makes no sense on a good copy, so reject it instead of silently ignoring it. */
    private void rejectDamageCharge(BigDecimal charge) {
        if (charge != null) {
            throw new ValidationException(
                    "Damage charge is only allowed when the book condition is DAMAGED");
        }
    }

    /**
     * A damaged or lost copy is gone for good, so it comes off the book's total. It already left
     * availableCopies at checkout. If an admin has since set the counts so that no copy is out,
     * there is nothing to take off.
     */
    private void writeOffCopy(BookLoan loan) {

        Book book = getBookByIdForUpdate(loan.getBook().getId());

        if (book.getTotalCopies() > book.getAvailableCopies()) {
            book.setTotalCopies(book.getTotalCopies() - 1);
            loan.setCopyWrittenOff(true);
        }
    }

    /** Puts a found copy back on the shelf, and back on the total if it was taken off. */
    private void restoreCopy(BookLoan loan) {

        Book book = getBookByIdForUpdate(loan.getBook().getId());

        if (loan.isCopyWrittenOff()) {
            book.setTotalCopies(book.getTotalCopies() + 1);
            loan.setCopyWrittenOff(false);
        }

        if (book.getAvailableCopies() < book.getTotalCopies()) {
            book.setAvailableCopies(book.getAvailableCopies() + 1);
        }
    }

    private void requireActiveLoan(BookLoan loan) {
        if (!BookLoanRepository.ACTIVE_STATUSES.contains(loan.getStatus())) {
            throw new ValidationException(
                    "Book loan is not active. Current status: " + loan.getStatus());
        }
    }

    /** Appends a labelled note to existing notes instead of overwriting them. */
    private void appendNotes(BookLoan loan, String label, String newNotes) {

        if (!hasText(newNotes)) {
            return;
        }

        String entry = "[" + label + "] " + newNotes.trim();
        String existing = loan.getNotes();
        String merged = hasText(existing) ? existing + "\n" + entry : entry;

        if (merged.length() > MAX_NOTES_LENGTH) {
            throw new ValidationException(
                    "Notes cannot exceed " + MAX_NOTES_LENGTH + " characters");
        }

        loan.setNotes(merged);
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }


    // =========================================
    // VALIDATION HELPERS
    // =========================================

    private void validateLoanDuration(Integer days) {
        if (days == null || days < MIN_LOAN_DAYS || days > MAX_LOAN_DAYS) {
            throw new ValidationException(
                    "Loan duration must be between " + MIN_LOAN_DAYS + " and " + MAX_LOAN_DAYS + " days");
        }
    }

    private void validateSort(Pageable pageable) {
        pageable.getSort().forEach(order -> {
            if (!ALLOWED_SORT_FIELDS.contains(order.getProperty())) {
                throw new ValidationException("Invalid sort field: " + order.getProperty());
            }
        });
    }


    // =========================================
    // LOOKUP HELPERS
    // =========================================

    private Subscription getUsersActiveSubscriptionById(Long userId) {

        return subscriptionRepository
                .findByUser_IdAndActiveTrue(userId)
                .orElseThrow(() ->
                        new NotFoundException(
                                "No active subscription found for user id: " + userId
                        )
                );
    }

    private Users getCurrentUser() {

        String username = SecurityContextHolder
                .getContext()
                .getAuthentication()
                .getName();

        Users user = userRepository.findByUsernameForUpdate(username)
                .orElseThrow(() ->
                        new NotFoundException(
                                "User not found with username: " + username
                        )
                );

        if (!user.getEnabled()) {
            throw new ForbiddenException(
                    "Your account is inactive. Please contact support."
            );
        }

        return user;
    }

    private Users getEnabledUserById(Long userId) {

        Users user = userRepository.findById(userId)
                .orElseThrow(() ->
                        new NotFoundException("User not found with id: " + userId)
                );

        if (!user.getEnabled()) {
            throw new ForbiddenException("User account is inactive");
        }

        return user;
    }

    private Book getBookByIdForUpdate(Long id) {
        return bookRepository.findByIdForUpdate(id)
                .orElseThrow(
                        () -> new NotFoundException("Book not found with id: " + id)
                );
    }

    private BookLoan getLoanByIdForUpdate(Long loanId) {
        return bookLoanRepository.findByIdForUpdate(loanId)
                .orElseThrow(
                        () -> new NotFoundException("Book Loan with id " + loanId + " not found")
                );
    }
}