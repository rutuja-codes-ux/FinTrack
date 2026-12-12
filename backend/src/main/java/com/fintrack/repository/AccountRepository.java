package com.fintrack.repository;

import com.fintrack.domain.entity.Account;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AccountRepository extends JpaRepository<Account, UUID> {
    List<Account> findByUserIdAndArchivedFalseOrderByIsDefaultDescNameAsc(UUID userId);
    List<Account> findByUserIdOrderByCreatedAtAsc(UUID userId);
    Optional<Account> findByIdAndUserId(UUID id, UUID userId);
}
