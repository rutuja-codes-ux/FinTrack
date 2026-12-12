package com.fintrack.dto.finance;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class Phase6Dtos {

    private Phase6Dtos() {}

    public record TaxSectionSummary(
        String sectionCode,
        String label,
        BigDecimal claimedAmount,
        BigDecimal limitAmount,
        BigDecimal remainingHeadroom,
        double utilizationPercent
    ) {}

    public record TaxItem(
        UUID transactionId,
        LocalDate date,
        String merchant,
        String categoryName,
        String taxTag,
        BigDecimal amount,
        String currency
    ) {}

    public record TaxSummaryResponse(
        int financialYear,
        String currency,
        BigDecimal totalTaggedDeductions,
        List<TaxSectionSummary> sections,
        List<TaxItem> transactions
    ) {}

    public record SessionInfoResponse(
        UUID id,
        String deviceLabel,
        String ipAddress,
        Instant createdAt,
        Instant lastUsedAt,
        Instant expiresAt
    ) {}

    public record SetPinRequest(
        @NotBlank @Pattern(regexp = "^\\d{4,8}$", message = "PIN must be 4 to 8 digits")
        String pin,
        @Min(1) @Max(120) Integer autoLockMinutes
    ) {}

    public record VerifyPinRequest(
        @NotBlank String pin
    ) {}

    public record WebAuthnEnrollRequest(
        @NotBlank String credentialId,
        @NotBlank String publicKey
    ) {}

    public record SecurityStatusResponse(
        boolean pinConfigured,
        boolean biometricConfigured,
        Integer autoLockMinutes
    ) {}

    public record RecordSettlementRequest(
        @NotBlank String fromMember,
        @NotBlank String toMember,
        @NotNull @DecimalMin("0.01") BigDecimal amount,
        String upiId
    ) {}
}
