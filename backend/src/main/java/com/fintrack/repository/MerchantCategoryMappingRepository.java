package com.fintrack.repository;

import com.fintrack.domain.entity.MerchantCategoryMapping;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MerchantCategoryMappingRepository extends JpaRepository<MerchantCategoryMapping, UUID> {
    Optional<MerchantCategoryMapping> findByUserIdAndMerchantKey(UUID userId, String merchantKey);
    List<MerchantCategoryMapping> findByUserIdOrderByUpdatedAtDesc(UUID userId);
}
