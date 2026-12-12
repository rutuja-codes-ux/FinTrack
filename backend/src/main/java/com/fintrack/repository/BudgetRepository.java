package com.fintrack.repository;

import com.fintrack.domain.entity.Budget;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BudgetRepository extends JpaRepository<Budget, UUID> {
    List<Budget> findByUserIdAndMonthAndYearOrderByCreatedAtAsc(UUID userId, Integer month, Integer year);
    List<Budget> findByUserIdOrderByYearDescMonthDesc(UUID userId);
    Optional<Budget> findByIdAndUserId(UUID id, UUID userId);
    Optional<Budget> findByUserIdAndCategoryIdAndMonthAndYear(UUID userId, UUID categoryId, Integer month, Integer year);
    Optional<Budget> findByUserIdAndCategoryIsNullAndMonthAndYear(UUID userId, Integer month, Integer year);
}
