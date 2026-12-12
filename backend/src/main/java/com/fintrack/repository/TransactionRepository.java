package com.fintrack.repository;

import com.fintrack.domain.entity.Transaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransactionRepository extends JpaRepository<Transaction, UUID>, JpaSpecificationExecutor<Transaction> {

    Optional<Transaction> findByIdAndUserId(UUID id, UUID userId);

    List<Transaction> findByIdInAndUserId(List<UUID> ids, UUID userId);

    List<Transaction> findByUserIdAndDeletedFalseOrderByTransactionDateDescCreatedAtDesc(UUID userId);

    @Query("""
        SELECT COALESCE(SUM(t.convertedAmount), 0)
        FROM Transaction t
        WHERE t.user.id = :userId
          AND t.deleted = false
          AND t.type = com.fintrack.domain.enums.TransactionType.EXPENSE
          AND t.transactionDate >= :startDate
          AND t.transactionDate <= :endDate
          AND (:categoryId IS NULL OR t.category.id = :categoryId)
        """)
    BigDecimal sumExpensesByPeriodAndCategory(
        @Param("userId") UUID userId,
        @Param("startDate") LocalDate startDate,
        @Param("endDate") LocalDate endDate,
        @Param("categoryId") UUID categoryId
    );

    @Query("""
        SELECT COALESCE(SUM(t.convertedAmount), 0)
        FROM Transaction t
        WHERE t.user.id = :userId
          AND t.deleted = false
          AND t.type = :type
          AND t.transactionDate >= :startDate
          AND t.transactionDate <= :endDate
        """)
    BigDecimal sumByUserAndTypeAndPeriod(
        @Param("userId") UUID userId,
        @Param("type") com.fintrack.domain.enums.TransactionType type,
        @Param("startDate") LocalDate startDate,
        @Param("endDate") LocalDate endDate
    );

    @Query("""
        SELECT t FROM Transaction t
        LEFT JOIN FETCH t.category
        LEFT JOIN FETCH t.account
        WHERE t.user.id = :userId
          AND t.deleted = false
          AND t.transactionDate >= :startDate
          AND t.transactionDate <= :endDate
        ORDER BY t.transactionDate DESC, t.createdAt DESC
        """)
    List<Transaction> findAllActiveInPeriodWithDetails(
        @Param("userId") UUID userId,
        @Param("startDate") LocalDate startDate,
        @Param("endDate") LocalDate endDate
    );
}
