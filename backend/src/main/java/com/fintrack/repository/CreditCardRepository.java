package com.fintrack.repository;

import com.fintrack.domain.entity.CreditCard;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CreditCardRepository extends JpaRepository<CreditCard, UUID> {
    List<CreditCard> findByUserIdOrderByCreatedAtAsc(UUID userId);
    Optional<CreditCard> findByIdAndUserId(UUID id, UUID userId);
}
