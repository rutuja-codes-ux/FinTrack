package com.fintrack.dto.transaction;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public record BulkTransactionRequest(
    @NotEmpty(message = "At least one transaction ID is required")
    List<UUID> transactionIds,

    @NotNull(message = "Bulk action is required")
    BulkAction action,

    UUID categoryId
) {
    public enum BulkAction {
        DELETE,
        RESTORE,
        UPDATE_CATEGORY
    }
}
