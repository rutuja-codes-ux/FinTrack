package com.fintrack.event;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Domain event emitted when a transaction mutates so budget thresholds and insights can react.
 */
public record TransactionChangedEvent(
    UUID userId,
    LocalDate transactionDate
) {}
