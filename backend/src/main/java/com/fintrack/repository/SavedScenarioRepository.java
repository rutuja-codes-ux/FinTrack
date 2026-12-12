package com.fintrack.repository;

import com.fintrack.domain.entity.SavedScenario;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SavedScenarioRepository extends JpaRepository<SavedScenario, UUID> {
    List<SavedScenario> findByUserIdOrderByUpdatedAtDesc(UUID userId);
    Optional<SavedScenario> findByIdAndUserId(UUID id, UUID userId);
}
