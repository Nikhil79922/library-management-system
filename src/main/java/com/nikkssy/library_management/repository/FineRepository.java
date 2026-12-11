package com.nikkssy.library_management.repository;

import com.nikkssy.library_management.entity.Fine;
import com.nikkssy.library_management.entity.enums.FineStatus;
import com.nikkssy.library_management.entity.enums.FineType;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface FineRepository extends JpaRepository<Fine, Long> {

    // The graphs the FineMapper needs: loan -> book, the latest payment's status and who settled it
    // (user id comes from the FK, no join needed)
    String LOAN_AND_BOOK = "bookLoan.book";

    // ---------- existence and counts ----------

    boolean existsByUser_IdAndStatus(Long userId, FineStatus status);

    boolean existsByBookLoan_IdAndType(Long loanId, FineType type);

    /** Number of fines a user has in the given status (used for the pending-fine summary). */
    long countByUser_IdAndStatus(Long userId, FineStatus status);

    // ---------- single fine ----------

    /** Locks only the fine row. Do not add a fetch graph here, it would lock the joined rows too. */
    @Query("select f from Fine f where f.id = :id")
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Fine> findByIdForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = {"bookLoan", LOAN_AND_BOOK, "payment", "settledBy"})
    @Query("select f from Fine f where f.id = :id")
    Optional<Fine> findWithDetailsById(@Param("id") Long id);

    @Query("select f from Fine f where f.bookLoan.id = :loanId and f.type = :type")
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Fine> findByLoanAndTypeForUpdate(@Param("loanId") Long loanId, @Param("type") FineType type);

    // ---------- locking queries used by online payment (always ordered by id) ----------

    @Query("""
            select f from Fine f
            where f.id in :ids
            order by f.id
            """)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<Fine> findAllByIdForUpdate(@Param("ids") Collection<Long> ids);

    @Query("""
            select f from Fine f
            where f.user.id = :userId
              and f.status = com.nikkssy.library_management.entity.enums.FineStatus.PENDING
            order by f.id
            """)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<Fine> findPendingByUserForUpdate(@Param("userId") Long userId);

    @Query("""
            select f from Fine f
            where f.payment.id = :paymentId
            order by f.id
            """)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<Fine> findByPaymentIdForUpdate(@Param("paymentId") Long paymentId);

    // ---------- lists ----------

    @EntityGraph(attributePaths = {"bookLoan", LOAN_AND_BOOK, "payment", "settledBy"})
    List<Fine> findByBookLoan_Id(Long loanId);

    @EntityGraph(attributePaths = {"bookLoan", LOAN_AND_BOOK, "payment", "settledBy"})
    @Query(value = """
            select f from Fine f
            where (:status is null or f.status = :status)
            """,
            countQuery = """
            select count(f) from Fine f
            where (:status is null or f.status = :status)
            """)
    Page<Fine> search(@Param("status") FineStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"bookLoan", LOAN_AND_BOOK, "payment", "settledBy"})
    @Query(value = """
            select f from Fine f
            where f.user.id = :userId
              and (:status is null or f.status = :status)
            """,
            countQuery = """
            select count(f) from Fine f
            where f.user.id = :userId
              and (:status is null or f.status = :status)
            """)
    Page<Fine> findByUser(@Param("userId") Long userId,
                          @Param("status") FineStatus status,
                          Pageable pageable);

    // ---------- totals ----------

    /** What is still owed. Returns null when the user has no pending fines; the service converts that to zero. */
    @Query("""
            select sum(f.amount - f.paidAmount) from Fine f
            where f.user.id = :userId
              and f.status = com.nikkssy.library_management.entity.enums.FineStatus.PENDING
            """)
    BigDecimal sumPendingByUser(@Param("userId") Long userId);
}