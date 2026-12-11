package com.nikkssy.library_management.repository;

import com.nikkssy.library_management.entity.BookLoan;
import com.nikkssy.library_management.entity.enums.BookLoanStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface BookLoanRepository extends JpaRepository<BookLoan, Long>,
        JpaSpecificationExecutor<BookLoan> {

    List<BookLoanStatus> ACTIVE_STATUSES =
            List.of(BookLoanStatus.CHECKED_OUT, BookLoanStatus.OVERDUE);

    /** Locks the loan row so concurrent check-in / renewal cannot run twice. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT bl FROM BookLoan bl WHERE bl.id = :id")
    Optional<BookLoan> findByIdForUpdate(@Param("id") Long id);

    @Query("""
            SELECT CASE WHEN COUNT(bl) > 0 THEN true ELSE false END
            FROM BookLoan bl
            WHERE bl.user.id = :userId
              AND bl.book.id = :bookId
              AND bl.status IN :statuses
            """)
    boolean existsActiveLoan(@Param("userId") Long userId,
                             @Param("bookId") Long bookId,
                             @Param("statuses") List<BookLoanStatus> statuses);

    @Query("""
            SELECT COUNT(bl)
            FROM BookLoan bl
            WHERE bl.user.id = :userId
              AND bl.status IN :statuses
            """)
    long countByUserAndStatuses(@Param("userId") Long userId,
                                @Param("statuses") List<BookLoanStatus> statuses);

    @Query("""
            SELECT COUNT(bl)
            FROM BookLoan bl
            WHERE bl.user.id = :userId
              AND bl.status IN :statuses
              AND bl.actualReturnDate IS NULL
              AND bl.dueDate < :now
            """)
    long countOverdue(@Param("userId") Long userId,
                      @Param("statuses") List<BookLoanStatus> statuses,
                      @Param("now") Instant now);

    /** Stores OVERDUE on loans that have gone past their due date. Run by LoanScheduler. */
    @Modifying
    @Query("""
            UPDATE BookLoan bl
               SET bl.status = com.nikkssy.library_management.entity.enums.BookLoanStatus.OVERDUE,
                   bl.updatedAt = :now
             WHERE bl.status = com.nikkssy.library_management.entity.enums.BookLoanStatus.CHECKED_OUT
               AND bl.actualReturnDate IS NULL
               AND bl.dueDate < :now
            """)
    int markOverdue(@Param("now") Instant now);

    // Convenience methods (same names the service already uses)

    default boolean hasActiveCheckout(Long userId, Long bookId) {
        return existsActiveLoan(userId, bookId, ACTIVE_STATUSES);
    }

    default long countActiveCheckoutByUser(Long userId) {
        return countByUserAndStatuses(userId, ACTIVE_STATUSES);
    }

    default long countOverDueBookLoanByUser(Long userId) {
        return countOverdue(userId, ACTIVE_STATUSES, Instant.now());
    }
}