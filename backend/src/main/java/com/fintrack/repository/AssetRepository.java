package com.fintrack.repository;

import com.fintrack.domain.entity.Asset;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AssetRepository extends JpaRepository<Asset, UUID> {
    List<Asset> findByUserIdOrderByCreatedAtAsc(UUID userId);
    Optional<Asset> findByIdAndUserId(UUID id, UUID userId);
}
