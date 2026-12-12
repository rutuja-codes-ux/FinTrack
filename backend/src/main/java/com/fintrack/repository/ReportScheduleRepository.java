package com.fintrack.repository;

import com.fintrack.domain.entity.ReportSchedule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReportScheduleRepository extends JpaRepository<ReportSchedule, UUID> {
    List<ReportSchedule> findByUserIdOrderByNextRunDateAsc(UUID userId);
    Optional<ReportSchedule> findByIdAndUserId(UUID id, UUID userId);
    List<ReportSchedule> findByActiveTrueAndNextRunDateLessThanEqual(LocalDate date);
}
