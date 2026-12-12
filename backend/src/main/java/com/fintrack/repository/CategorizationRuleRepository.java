package com.fintrack.repository;

import com.fintrack.domain.entity.CategorizationRule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CategorizationRuleRepository extends JpaRepository<CategorizationRule, UUID> {
    List<CategorizationRule> findByUserIdOrderByCreatedAtAsc(UUID userId);
    Optional<CategorizationRule> findByIdAndUserId(UUID id, UUID userId);
}
