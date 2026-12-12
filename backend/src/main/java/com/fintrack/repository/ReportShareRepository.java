package com.fintrack.repository;

import com.fintrack.domain.entity.ReportShare;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ReportShareRepository extends JpaRepository<ReportShare, UUID> {
    Optional<ReportShare> findByToken(String token);
    Optional<ReportShare> findByIdAndUserId(UUID id, UUID userId);
}
