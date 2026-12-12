package com.fintrack.repository;

import com.fintrack.domain.entity.Loan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LoanRepository extends JpaRepository<Loan, UUID> {
    List<Loan> findByUserIdOrderByNextDueDateAsc(UUID userId);
    Optional<Loan> findByIdAndUserId(UUID id, UUID userId);
}
