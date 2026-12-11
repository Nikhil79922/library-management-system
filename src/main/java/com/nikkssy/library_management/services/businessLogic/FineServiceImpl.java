package com.nikkssy.library_management.services.businessLogic;

import com.nikkssy.library_management.config.library.LibraryProperties;
import com.nikkssy.library_management.dto.commonRes.PageResponse;
import com.nikkssy.library_management.dto.fine.response.FineHistoryResponse;
import com.nikkssy.library_management.dto.fine.response.FinePolicyResponse;
import com.nikkssy.library_management.dto.fine.response.FineResponse;
import com.nikkssy.library_management.dto.fine.response.FineSummaryResponse;
import com.nikkssy.library_management.dto.refund.response.RefundResponse;
import com.nikkssy.library_management.entity.BookLoan;
import com.nikkssy.library_management.entity.Fine;
import com.nikkssy.library_management.entity.FinePayment;
import com.nikkssy.library_management.entity.Payment;
import com.nikkssy.library_management.entity.PaymentRefund;
import com.nikkssy.library_management.entity.Users;
import com.nikkssy.library_management.entity.enums.FineSettlementSource;
import com.nikkssy.library_management.entity.enums.FineStatus;
import com.nikkssy.library_management.entity.enums.FineType;
import com.nikkssy.library_management.entity.enums.PaymentStatus;
import com.nikkssy.library_management.exception.ForbiddenException;
import com.nikkssy.library_management.exception.NotFoundException;
import com.nikkssy.library_management.exception.ValidationException;
import com.nikkssy.library_management.mapper.FineMapper;
import com.nikkssy.library_management.mapper.RefundMapper;
import com.nikkssy.library_management.repository.FinePaymentRepository;
import com.nikkssy.library_management.repository.FineRepository;
import com.nikkssy.library_management.repository.PaymentRefundRepository;
import com.nikkssy.library_management.repository.UserRepository;
import com.nikkssy.library_management.services.helper.fines.OverdueFineCalculator;
import com.nikkssy.library_management.services.helper.fines.OverdueFineCalculator.OverdueFine;
import com.nikkssy.library_management.services.impl.FineService;
import com.nikkssy.library_management.services.impl.RefundService;
import com.nikkssy.library_management.services.impl.auth.AuthService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FineServiceImpl implements FineService {

    private static final Set<String> ALLOWED_SORT_FIELDS =
            Set.of("id", "type", "amount", "status", "settledDate", "createdAt");

    private final FineRepository fineRepository;
    private final FineMapper fineMapper;
    private final UserRepository userRepository;
    private final AuthService authService;
    private final FinePaymentRepository finePaymentRepository;
    private final PaymentRefundRepository refundRepository;
    private final RefundMapper refundMapper;
    private final RefundService refundService;
    private final OverdueFineCalculator overdueFineCalculator;
    private final LibraryProperties properties;


    // =========================================
    // RECORDING (called from BookLoanServiceImpl)
    // =========================================

    @Override
    @Transactional
    public void recordOverdueFine(BookLoan loan, Instant until) {

        OverdueFine late = overdueFineCalculator.calculate(loan.getDueDate(), until);
        if (late.lateDays() == 0) {
            return;
        }

        String reason = "Returned/reported " + late.lateDays() + " day(s) late"
                + (late.capped() ? " (fine capped)" : "");

        recordFine(loan, FineType.OVERDUE, late.amount(), reason);
    }

    @Override
    @Transactional
    public void recordFine(BookLoan loan, FineType type, BigDecimal amount, String reason) {

        if (amount == null || amount.signum() <= 0) {
            return;
        }

        // The loan row is locked by the caller, and (book_loan_id, type) is unique in the DB as a backstop
        if (fineRepository.existsByBookLoan_IdAndType(loan.getId(), type)) {
            throw new ValidationException(type + " fine already exists for loan " + loan.getId());
        }

        Fine fine = new Fine();
        fine.setUser(loan.getUser());
        fine.setBookLoan(loan);
        fine.setType(type);
        fine.setAmount(amount.setScale(2, RoundingMode.HALF_UP));
        fine.setStatus(FineStatus.PENDING);
        fine.setReason(reason);

        fineRepository.save(fine);
    }

    @Override
    public boolean hasPendingFines(Long userId) {
        return fineRepository.existsByUser_IdAndStatus(userId, FineStatus.PENDING);
    }

    @Override
    public BigDecimal getPendingTotal(Long userId) {
        BigDecimal total = fineRepository.sumPendingByUser(userId);
        return total == null ? BigDecimal.ZERO.setScale(2) : total;
    }


    // =========================================
    // ONLINE PAYMENT SUPPORT (called from PaymentServiceImpl)
    // =========================================

    /** Locks and validates the fines a member wants to pay online. */
    @Override
    @Transactional
    public List<Fine> lockPayableFines(Long userId, List<Long> fineIds, boolean payAllPending) {

        boolean hasIds = fineIds != null && !fineIds.isEmpty();

        if (payAllPending == hasIds) {
            throw new ValidationException(
                    "Provide either fineIds or payAllPending = true, not both and not neither");
        }

        List<Fine> fines;

        if (payAllPending) {

            fines = fineRepository.findPendingByUserForUpdate(userId);

            if (fines.isEmpty()) {
                throw new ValidationException("You have no pending fines to pay");
            }

        } else {

            List<Long> distinctIds = fineIds.stream().distinct().sorted().toList();

            fines = fineRepository.findAllByIdForUpdate(distinctIds);

            if (fines.size() != distinctIds.size()) {
                throw new NotFoundException("One or more fines were not found");
            }

            for (Fine fine : fines) {
                if (!Objects.equals(fine.getUser().getId(), userId)) {
                    throw new ForbiddenException(
                            "You are not authorized to pay one or more of these fines");
                }
            }
        }

        for (Fine fine : fines) {

            if (fine.getStatus() != FineStatus.PENDING) {
                throw new ValidationException(
                        "Fine " + fine.getId() + " is not pending. Current status: " + fine.getStatus());
            }

            if (hasPaymentInProgress(fine)) {
                throw new ValidationException(
                        "A payment is already in progress for fine " + fine.getId());
            }
        }

        return fines;
    }

    @Override
    @Transactional
    public void attachPayment(List<Fine> fines, Payment payment) {

        for (Fine fine : fines) {

            // The payment is the sum of what the fines owe, or with a single fine possibly only part of it
            BigDecimal amount = fines.size() == 1 ? payment.getAmount() : fine.getOutstanding();

            fine.setPayment(payment);
            finePaymentRepository.save(
                    new FinePayment(fine, payment, FineSettlementSource.ONLINE_PAYMENT, amount));
        }
    }

    /** Called once a payment is CONFIRMED. Safe to call twice: only what is still owed changes. */
    @Override
    @Transactional
    public BigDecimal settleFinesForPayment(Payment payment) {

        List<FinePayment> parts = finePaymentRepository.findByPayment_IdOrderByFine_Id(payment.getId());

        // Reading the id of a lazy fine doesn't load it, so the lock below reads the fines fresh
        Map<Long, Fine> fines = (parts.isEmpty()
                ? fineRepository.findByPaymentIdForUpdate(payment.getId())
                : fineRepository.findAllByIdForUpdate(parts.stream().map(p -> p.getFine().getId()).toList()))
                .stream()
                .collect(Collectors.toMap(Fine::getId, Function.identity(), (x, y) -> x, LinkedHashMap::new));

        // An order created before fine_payments existed: it covers each of its fines in full
        if (parts.isEmpty()) {
            parts = fines.values().stream()
                    .map(fine -> finePaymentRepository.save(new FinePayment(
                            fine, payment, FineSettlementSource.ONLINE_PAYMENT, fine.getAmount())))
                    .toList();
        }

        BigDecimal leftOver = payment.getAmount();

        for (FinePayment part : parts) {

            Fine fine = fines.get(part.getFine().getId());
            BigDecimal applied = part.getAmount().min(fine.getOutstanding());

            if (applied.signum() <= 0) {
                log.warn("Fine {} was already {} when payment {} was confirmed",
                        fine.getId(), fine.getStatus(), payment.getTransactionId());
                continue;
            }

            part.setAppliedAmount(applied);
            leftOver = leftOver.subtract(applied);

            addPaid(fine, applied, payment, FineSettlementSource.ONLINE_PAYMENT, null);
        }

        return leftOver;
    }

    /** Adds to what has been paid, and closes the fine once nothing is owed. */
    private void addPaid(Fine fine, BigDecimal amount, Payment payment, FineSettlementSource source, Users admin) {

        fine.setPaidAmount(fine.getPaidAmount().add(amount));

        if (fine.getOutstanding().signum() > 0) {
            return;
        }

        // The payment that finished it, which need not be the latest one started
        if (payment != null) {
            fine.setPayment(payment);
        }

        close(fine, FineStatus.PAID, source, admin);
    }

    private void close(Fine fine, FineStatus status, FineSettlementSource source, Users admin) {
        fine.setStatus(status);
        fine.setSettledDate(Instant.now());
        fine.setSettlementSource(source);
        fine.setSettledBy(admin);
    }

    private boolean hasPaymentInProgress(Fine fine) {
        Payment payment = fine.getPayment();
        return payment != null
                && (payment.getPaymentStatus() == PaymentStatus.PENDING
                || payment.getPaymentStatus() == PaymentStatus.PROCESSING);
    }


    // =========================================
    // ADMIN SETTLEMENT (desk payment / waiver)
    // =========================================

    @Override
    @Transactional
    public FineResponse payFine(Long fineId, BigDecimal amount) {

        Fine fine = lockSettleable(fineId);

        BigDecimal owed = fine.getOutstanding();
        BigDecimal paid = amount == null ? owed : amount.setScale(2, RoundingMode.HALF_UP);

        if (paid.compareTo(owed) > 0) {
            throw new ValidationException("Only Rs " + owed.toPlainString() + " is still owed on this fine");
        }

        FinePayment part = new FinePayment(fine, null, FineSettlementSource.ADMIN_DESK, paid);
        part.setAppliedAmount(paid);
        finePaymentRepository.save(part);

        addPaid(fine, paid, null, FineSettlementSource.ADMIN_DESK, currentAdmin());

        return fineMapper.toResponse(fine);
    }

    @Override
    @Transactional
    public FineResponse waiveFine(Long fineId, String reason) {

        Fine fine = lockSettleable(fineId);
        waive(fine, reason.trim());

        return fineMapper.toResponse(fine);
    }

    @Override
    @Transactional
    public FineResponse refundFine(Long fineId, BigDecimal amount, String reason) {

        Fine fine = fineRepository.findByIdForUpdate(fineId)
                .orElseThrow(() -> fineNotFound(fineId));

        if (fine.getStatus() == FineStatus.PENDING) {
            throw new ValidationException("Only a settled fine can be refunded. Waive this one first");
        }

        BigDecimal refundable = fine.getRefundable();
        if (refundable.signum() <= 0) {
            throw new ValidationException("There is nothing to refund on this fine");
        }

        BigDecimal refund = amount == null ? refundable : amount.setScale(2, RoundingMode.HALF_UP);
        if (refund.compareTo(refundable) > 0) {
            throw new ValidationException("Only Rs " + refundable.toPlainString() + " can be refunded on this fine");
        }

        refundService.refundFine(fine, refund, reason.trim());

        return fineMapper.toResponse(fine);
    }

    @Override
    @Transactional
    public void reverseLostFine(BookLoan loan, boolean refundPaid) {

        Fine fine = fineRepository.findByLoanAndTypeForUpdate(loan.getId(), FineType.LOST).orElse(null);
        if (fine == null) {
            return;
        }

        if (fine.getStatus() == FineStatus.PENDING) {
            requireNoPaymentInProgress(fine);
            waive(fine, "Book found");
        }

        if (refundPaid && fine.getRefundable().signum() > 0) {
            refundService.refundFine(fine, fine.getRefundable(), "Book found");
        }
    }

    private void waive(Fine fine, String reason) {
        fine.setWaiverReason(reason);
        close(fine, FineStatus.WAIVED, FineSettlementSource.ADMIN_WAIVER, currentAdmin());
    }

    /** Locks the fine row only. The mapper's lazy loads afterwards cost a few queries for a single fine. */
    private Fine lockSettleable(Long fineId) {

        Fine fine = fineRepository.findByIdForUpdate(fineId)
                .orElseThrow(() -> fineNotFound(fineId));

        if (fine.getStatus() != FineStatus.PENDING) {
            throw new ValidationException("Fine is not pending. Current status: " + fine.getStatus());
        }

        requireNoPaymentInProgress(fine);

        return fine;
    }

    private void requireNoPaymentInProgress(Fine fine) {
        if (hasPaymentInProgress(fine)) {
            throw new ValidationException(
                    "An online payment is in progress for this fine. Wait for it to finish or expire");
        }
    }

    private Users currentAdmin() {
        return userRepository.getReferenceById(authService.getCurrentUser().id());
    }


    // =========================================
    // READS
    // =========================================

    @Override
    public FineResponse getFineById(Long fineId) {
        return fineRepository.findWithDetailsById(fineId)
                .map(fineMapper::toResponse)
                .orElseThrow(() -> fineNotFound(fineId));
    }

    @Override
    public PageResponse<FineResponse> getMyFines(FineStatus status, Pageable pageable) {
        validateSort(pageable);
        Long userId = authService.getCurrentUser().id();
        return PageResponse.from(
                fineRepository.findByUser(userId, status, pageable).map(fineMapper::toMemberResponse));
    }

    @Override
    public FineHistoryResponse getMyFineHistory(Long fineId) {

        Fine fine = fineRepository.findById(fineId)
                .orElseThrow(() -> fineNotFound(fineId));

        if (!Objects.equals(fine.getUser().getId(), authService.getCurrentUser().id())) {
            throw new ForbiddenException("You are not authorized to view this fine");
        }

        return buildHistory(fineId, refundMapper::toMemberResponse);
    }

    @Override
    public FineHistoryResponse getFineHistory(Long fineId) {

        if (!fineRepository.existsById(fineId)) {
            throw fineNotFound(fineId);
        }

        return buildHistory(fineId, refundMapper::toResponse);
    }

    private FineHistoryResponse buildHistory(Long fineId, Function<PaymentRefund, RefundResponse> toRefund) {
        return new FineHistoryResponse(
                finePaymentRepository.findByFine_IdOrderByIdDesc(fineId).stream()
                        .map(fineMapper::toPaymentResponse).toList(),
                refundRepository.findByFine_IdOrderByIdDesc(fineId).stream()
                        .map(toRefund).toList()
        );
    }

    @Override
    public FinePolicyResponse getPolicy() {
        return new FinePolicyResponse(
                properties.fines().perDay(),
                properties.fines().maxOverdue(),
                properties.loans().renewalExtensionDays(),
                properties.loans().maxRenewals(),
                properties.payments().pendingTimeout().toMinutes()
        );
    }

    @Override
    public FineSummaryResponse getMyFineSummary() {
        return buildSummary(authService.getCurrentUser().id());
    }

    @Override
    public PageResponse<FineResponse> getFines(FineStatus status, Pageable pageable) {
        validateSort(pageable);
        return toPageResponse(fineRepository.search(status, pageable));
    }

    @Override
    public PageResponse<FineResponse> getUserFines(Long userId, FineStatus status, Pageable pageable) {
        validateSort(pageable);

        if (!userRepository.existsById(userId)) {
            throw new NotFoundException("User not found with id: " + userId);
        }

        return toPageResponse(fineRepository.findByUser(userId, status, pageable));
    }

    @Override
    public FineSummaryResponse getUserFineSummary(Long userId) {

        if (!userRepository.existsById(userId)) {
            throw new NotFoundException("User not found with id: " + userId);
        }

        return buildSummary(userId);
    }

    @Override
    public List<FineResponse> getLoanFines(Long loanId) {
        return fineMapper.toResponseList(fineRepository.findByBookLoan_Id(loanId));
    }


    // =========================================
    // HELPERS
    // =========================================

    private FineSummaryResponse buildSummary(Long userId) {
        long count = fineRepository.countByUser_IdAndStatus(userId, FineStatus.PENDING);
        return new FineSummaryResponse(getPendingTotal(userId), count, count > 0);
    }

    private PageResponse<FineResponse> toPageResponse(Page<Fine> page) {
        return PageResponse.from(page.map(fineMapper::toResponse));
    }

    private NotFoundException fineNotFound(Long fineId) {
        return new NotFoundException("Fine with id " + fineId + " not found");
    }

    private void validateSort(Pageable pageable) {
        pageable.getSort().forEach(order -> {
            if (!ALLOWED_SORT_FIELDS.contains(order.getProperty())) {
                throw new ValidationException("Invalid sort field: " + order.getProperty());
            }
        });
    }
}