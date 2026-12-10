package com.nikkssy.library_management.services.businessLogic;

import com.nikkssy.library_management.dto.commonRes.PageResponse;
import com.nikkssy.library_management.dto.fine.response.FineResponse;
import com.nikkssy.library_management.dto.fine.response.FineSummaryResponse;
import com.nikkssy.library_management.entity.BookLoan;
import com.nikkssy.library_management.entity.Fine;
import com.nikkssy.library_management.entity.enums.FineStatus;
import com.nikkssy.library_management.entity.enums.FineType;
import com.nikkssy.library_management.exception.NotFoundException;
import com.nikkssy.library_management.exception.ValidationException;
import com.nikkssy.library_management.mapper.FineMapper;
import com.nikkssy.library_management.repository.FineRepository;
import com.nikkssy.library_management.repository.UserRepository;
import com.nikkssy.library_management.services.impl.FineService;
import com.nikkssy.library_management.services.impl.auth.AuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FineServiceImpl implements FineService {

    // Fine policy (INR)
    private static final BigDecimal FINE_PER_DAY = new BigDecimal("5.00");
    private static final BigDecimal MAX_OVERDUE_FINE = new BigDecimal("500.00");
    private static final long SECONDS_PER_DAY = 86_400L;

    private static final Set<String> ALLOWED_SORT_FIELDS =
            Set.of("id", "type", "amount", "status", "settledDate", "createdAt");

    private final FineRepository fineRepository;
    private final FineMapper fineMapper;
    private final UserRepository userRepository;
    private final AuthService authService;


    // =========================================
    // RECORDING (called from BookLoanServiceImpl)
    // =========================================

    @Override
    @Transactional
    public void recordOverdueFine(BookLoan loan, Instant until) {

        long lateDays = calculateLateDays(loan.getDueDate(), until);
        if (lateDays == 0) {
            return;
        }

        BigDecimal uncapped = FINE_PER_DAY.multiply(BigDecimal.valueOf(lateDays));
        BigDecimal amount = uncapped.min(MAX_OVERDUE_FINE).setScale(2, RoundingMode.HALF_UP);

        String reason = "Returned/reported " + lateDays + " day(s) late"
                + (uncapped.compareTo(MAX_OVERDUE_FINE) > 0 ? " (fine capped)" : "");

        recordFine(loan, FineType.OVERDUE, amount, reason);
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
    // SETTLEMENT
    // =========================================

    @Override
    @Transactional
    public FineResponse payFine(Long fineId) {
        return settle(fineId, FineStatus.PAID);
    }

    @Override
    @Transactional
    public FineResponse waiveFine(Long fineId) {
        return settle(fineId, FineStatus.WAIVED);
    }

    private FineResponse settle(Long fineId, FineStatus target) {

        // Lock the fine row only. The mapper's lazy loads afterwards cost 2 queries for a single fine.
        Fine fine = fineRepository.findByIdForUpdate(fineId)
                .orElseThrow(() -> fineNotFound(fineId));

        if (fine.getStatus() != FineStatus.PENDING) {
            throw new ValidationException("Fine is not pending. Current status: " + fine.getStatus());
        }

        fine.setStatus(target);
        fine.setSettledDate(Instant.now());

        return fineMapper.toResponse(fine);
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
        return toPageResponse(fineRepository.findByUser(userId, status, pageable));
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
    public List<FineResponse> getLoanFines(Long loanId) {
        return fineMapper.toResponseList(fineRepository.findByBookLoan_Id(loanId));
    }

    @Override
    public FineSummaryResponse getMyFineSummary() {
        return buildSummary(authService.getCurrentUser().id());
    }

    @Override
    public FineSummaryResponse getUserFineSummary(Long userId) {
        if (!userRepository.existsById(userId)) {
            throw new NotFoundException("User not found with id: " + userId);
        }
        return buildSummary(userId);
    }

    private FineSummaryResponse buildSummary(Long userId) {
        long count = fineRepository.countByUser_IdAndStatus(userId, FineStatus.PENDING);
        return new FineSummaryResponse(getPendingTotal(userId), count, count > 0);
    }


    // =========================================
    // HELPERS
    // =========================================

    /** Started days late (any part of a day counts as a full day). Zero when on time. */
    private long calculateLateDays(Instant dueDate, Instant until) {

        if (dueDate == null || !until.isAfter(dueDate)) {
            return 0;
        }

        long seconds = Duration.between(dueDate, until).getSeconds();
        return (seconds + SECONDS_PER_DAY - 1) / SECONDS_PER_DAY;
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