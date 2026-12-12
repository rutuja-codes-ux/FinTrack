package com.fintrack.repository;

import com.fintrack.domain.entity.SplitGroup;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SplitGroupRepository extends JpaRepository<SplitGroup, UUID> {
    List<SplitGroup> findByUserIdOrderByCreatedAtDesc(UUID userId);
    Optional<SplitGroup> findByIdAndUserId(UUID id, UUID userId);
}
