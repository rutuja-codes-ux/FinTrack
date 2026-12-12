package com.fintrack.domain.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User extends BaseAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(unique = true, length = 255)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Column(name = "default_currency", nullable = false, length = 3)
    @Builder.Default
    private String defaultCurrency = "USD";

    @Column(name = "theme_preference", nullable = false, length = 20)
    @Builder.Default
    private String themePreference = "system";

    @Column(name = "accent_color", nullable = false, length = 20)
    @Builder.Default
    private String accentColor = "indigo";

    @Column(name = "onboarding_completed", nullable = false)
    @Builder.Default
    private boolean onboardingCompleted = false;

    @Column(name = "monthly_budget_limit", precision = 15, scale = 2)
    private BigDecimal monthlyBudgetLimit;

    @Column(nullable = false, length = 20)
    @Builder.Default
    private String role = "USER";

    @Column(name = "pin_hash", length = 255)
    private String pinHash;

    @Column(name = "webauthn_credential_id", length = 255)
    private String webauthnCredentialId;

    @Column(name = "webauthn_public_key", columnDefinition = "TEXT")
    private String webauthnPublicKey;

    @Column(name = "auto_lock_minutes", nullable = false)
    @Builder.Default
    private Integer autoLockMinutes = 5;

    @Column(name = "is_guest", nullable = false)
    @Builder.Default
    private boolean guest = false;

    @Column(name = "guest_expires_at")
    private Instant guestExpiresAt;
}
