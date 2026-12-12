package com.fintrack.repository;

import com.fintrack.domain.entity.RecurringRule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RecurringRuleRepository extends JpaRepository<RecurringRule, UUID> {
    List<RecurringRule> findByUserIdOrderByNextDueDateAsc(UUID userId);
    Optional<RecurringRule> findByIdAndUserId(UUID id, UUID userId);
    List<RecurringRule> findByActiveTrueAndNextDueDateLessThanEqual(LocalDate date);
    List<RecurringRule> findByUserIdAndActiveTrueAndNextDueDateBetweenOrderByNextDueDateAsc(
        UUID userId, LocalDate start, LocalDate end);
}
