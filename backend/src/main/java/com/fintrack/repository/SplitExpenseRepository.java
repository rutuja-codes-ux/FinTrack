package com.fintrack.repository;

import com.fintrack.domain.entity.SplitExpense;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SplitExpenseRepository extends JpaRepository<SplitExpense, UUID> {
    List<SplitExpense> findByGroupIdAndUserIdOrderByExpenseDateDescCreatedAtDesc(UUID groupId, UUID userId);
    List<SplitExpense> findByUserIdOrderByExpenseDateDesc(UUID userId);
    Optional<SplitExpense> findByIdAndUserId(UUID id, UUID userId);
}
