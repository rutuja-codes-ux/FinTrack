package com.fintrack.service;

import com.fintrack.domain.entity.PasswordResetToken;
import com.fintrack.domain.entity.RefreshToken;
import com.fintrack.domain.entity.User;
import com.fintrack.dto.auth.*;
import com.fintrack.exception.BadRequestException;
import com.fintrack.exception.ConflictException;
import com.fintrack.exception.UnauthorizedException;
import com.fintrack.mapper.UserMapper;
import com.fintrack.repository.PasswordResetTokenRepository;
import com.fintrack.repository.RefreshTokenRepository;
import com.fintrack.repository.UserRepository;
import com.fintrack.security.JwtService;
import com.fintrack.security.TokenHashUtil;
import com.fintrack.service.fixtures.GuestFixtureService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

/**
 * Handles registration, authentication, JWT refresh token rotation, and password resets.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final UserMapper userMapper;
    private final DefaultDataService defaultDataService;
    private final GuestFixtureService guestFixtureService;
    private final MailNotificationService mailNotificationService;

    @Value("${app.jwt.refresh-expiration-ms}")
    private long refreshExpirationMs;

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        return register(request, "Web Browser", null);
    }

    @Transactional
    public AuthResponse register(RegisterRequest request, String deviceLabel, String ipAddress) {
        String normalizedEmail = request.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException("An account with this email already exists");
        }

        String currency = request.defaultCurrency() != null && !request.defaultCurrency().isBlank()
            ? request.defaultCurrency().toUpperCase()
            : "USD";

        User user = User.builder()
            .email(normalizedEmail)
            .passwordHash(passwordEncoder.encode(request.password()))
            .fullName(request.fullName().trim())
            .defaultCurrency(currency)
            .build();

        user = userRepository.save(user);
        defaultDataService.seedDefaultsForUser(user);

        log.info("Registered new userId={}", user.getId());
        return issueTokenPair(user, deviceLabel, ipAddress);
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        return login(request, "Web Browser", null);
    }

    @Transactional
    public AuthResponse login(LoginRequest request, String deviceLabel, String ipAddress) {
        String normalizedEmail = request.email().trim().toLowerCase();
        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
            .orElseThrow(() -> new UnauthorizedException("Invalid email or password"));

        if (user.isGuest() || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new UnauthorizedException("Invalid email or password");
        }

        return issueTokenPair(user, deviceLabel, ipAddress);
    }

    @Transactional
    public AuthResponse createGuestSession(String currency, String deviceLabel, String ipAddress) {
        String resolvedCurrency = currency != null && !currency.isBlank() ? currency.trim().toUpperCase() : "USD";
        User guest = User.builder()
            .email(null)
            .passwordHash(passwordEncoder.encode(UUID.randomUUID().toString()))
            .fullName("Guest User")
            .defaultCurrency(resolvedCurrency)
            .onboardingCompleted(true)
            .guest(true)
            .guestExpiresAt(Instant.now().plus(24, ChronoUnit.HOURS))
            .build();

        guest = userRepository.save(guest);
        defaultDataService.seedDefaultsForUser(guest);
        guestFixtureService.populateGuestWorkspace(guest);

        log.info("Created isolated 24h guest session userId={}", guest.getId());
        return issueTokenPair(guest, deviceLabel, ipAddress);
    }

    @Transactional
    public AuthResponse upgradeGuestAccount(UUID userId, GuestUpgradeRequest request, String deviceLabel, String ipAddress) {
        User user = userRepository.findById(userId)
            .orElseThrow(() -> new UnauthorizedException("User not found"));
        if (!user.isGuest()) {
            throw new BadRequestException("Account is already registered");
        }

        String normalizedEmail = request.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException("An account with this email already exists");
        }

        user.setEmail(normalizedEmail);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        if (request.fullName() != null && !request.fullName().isBlank()) {
            user.setFullName(request.fullName().trim());
        } else if ("Guest User".equals(user.getFullName())) {
            user.setFullName(normalizedEmail.substring(0, normalizedEmail.indexOf('@')));
        }
        user.setGuest(false);
        user.setGuestExpiresAt(null);
        user = userRepository.save(user);

        log.info("Upgraded guest session in-place userId={}", user.getId());
        return issueTokenPair(user, deviceLabel, ipAddress);
    }

    @Scheduled(cron = "0 0 * * * *")
    @Transactional
    public int cleanupExpiredGuests() {
        List<User> expired = userRepository.findByGuestTrueAndGuestExpiresAtBefore(Instant.now());
        if (!expired.isEmpty()) {
            userRepository.deleteAll(expired);
            log.info("Cleaned up {} expired guest account(s)", expired.size());
        }
        return expired.size();
    }

    @Transactional(noRollbackFor = UnauthorizedException.class)
    public AuthResponse refresh(RefreshTokenRequest request) {
        String tokenHash = TokenHashUtil.sha256(request.refreshToken());
        RefreshToken existing = refreshTokenRepository.findByTokenHash(tokenHash)
            .orElseThrow(() -> new UnauthorizedException("Invalid refresh token"));

        if (existing.isRevoked()) {
            // Possible refresh token replay attack: revoke all active sessions for this user
            refreshTokenRepository.revokeAllActiveByUserId(existing.getUser().getId());
            log.warn("Detected reuse of revoked refresh token for userId={}", existing.getUser().getId());
            throw new UnauthorizedException("Refresh token has been revoked. Please log in again.");
        }

        if (existing.getExpiresAt().isBefore(Instant.now())) {
            existing.setRevoked(true);
            refreshTokenRepository.save(existing);
            throw new UnauthorizedException("Refresh token expired. Please log in again.");
        }

        String rawNewRefreshToken = TokenHashUtil.generateOpaqueToken();
        String newRefreshHash = TokenHashUtil.sha256(rawNewRefreshToken);

        existing.setRevoked(true);
        existing.setReplacedByTokenHash(newRefreshHash);
        refreshTokenRepository.save(existing);

        User user = existing.getUser();
        RefreshToken nextToken = RefreshToken.builder()
            .user(user)
            .tokenHash(newRefreshHash)
            .expiresAt(Instant.now().plusMillis(refreshExpirationMs))
            .deviceLabel(existing.getDeviceLabel())
            .ipAddress(existing.getIpAddress())
            .lastUsedAt(Instant.now())
            .build();
        refreshTokenRepository.save(nextToken);

        String accessToken = jwtService.generateAccessToken(user.getId(), user.getEmail(), user.getRole());
        return new AuthResponse(
            accessToken,
            rawNewRefreshToken,
            "Bearer",
            jwtService.getAccessExpirationSeconds(),
            userMapper.toProfileResponse(user)
        );
    }

    @Transactional
    public void logout(UUID userId, RefreshTokenRequest request) {
        if (request != null && request.refreshToken() != null && !request.refreshToken().isBlank()) {
            String hash = TokenHashUtil.sha256(request.refreshToken());
            refreshTokenRepository.findByTokenHash(hash).ifPresent(token -> {
                if (token.getUser().getId().equals(userId)) {
                    token.setRevoked(true);
                    refreshTokenRepository.save(token);
                }
            });
        } else {
            refreshTokenRepository.revokeAllActiveByUserId(userId);
        }
    }

    @Transactional
    public void changePassword(UUID userId, ChangePasswordRequest request) {
        User user = userRepository.findById(userId)
            .orElseThrow(() -> new UnauthorizedException("User not found"));

        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new BadRequestException("Current password is incorrect");
        }
        if (request.currentPassword().equals(request.newPassword())) {
            throw new BadRequestException("New password must be different from current password");
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        refreshTokenRepository.revokeAllActiveByUserId(userId);
    }

    @Transactional
    public void forgotPassword(ForgotPasswordRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        userRepository.findByEmailIgnoreCase(normalizedEmail).ifPresent(user -> {
            String rawToken = TokenHashUtil.generateOpaqueToken();
            PasswordResetToken resetToken = PasswordResetToken.builder()
                .user(user)
                .tokenHash(TokenHashUtil.sha256(rawToken))
                .expiresAt(Instant.now().plus(30, ChronoUnit.MINUTES))
                .build();
            passwordResetTokenRepository.save(resetToken);

            mailNotificationService.sendEmail(
                user.getEmail(),
                "FinTrack Password Reset",
                "Use this token within 30 minutes to reset your password: " + rawToken
            );
            log.info("Issued password reset token for userId={}", user.getId());
        });
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        String tokenHash = TokenHashUtil.sha256(request.token());
        PasswordResetToken resetToken = passwordResetTokenRepository.findByTokenHash(tokenHash)
            .orElseThrow(() -> new BadRequestException("Invalid or expired reset token"));

        if (resetToken.isUsed() || resetToken.getExpiresAt().isBefore(Instant.now())) {
            throw new BadRequestException("Invalid or expired reset token");
        }

        User user = resetToken.getUser();
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);

        resetToken.setUsed(true);
        passwordResetTokenRepository.save(resetToken);
        refreshTokenRepository.revokeAllActiveByUserId(user.getId());
    }

    private AuthResponse issueTokenPair(User user, String deviceLabel, String ipAddress) {
        String accessToken = jwtService.generateAccessToken(user.getId(), user.getEmail(), user.getRole());
        String rawRefreshToken = TokenHashUtil.generateOpaqueToken();
        String safeDevice = deviceLabel != null && !deviceLabel.isBlank()
            ? deviceLabel.substring(0, Math.min(155, deviceLabel.length()))
            : "Web Browser";
        RefreshToken refreshEntity = RefreshToken.builder()
            .user(user)
            .tokenHash(TokenHashUtil.sha256(rawRefreshToken))
            .expiresAt(Instant.now().plusMillis(refreshExpirationMs))
            .deviceLabel(safeDevice)
            .ipAddress(ipAddress)
            .lastUsedAt(Instant.now())
            .build();
        refreshTokenRepository.save(refreshEntity);

        return new AuthResponse(
            accessToken,
            rawRefreshToken,
            "Bearer",
            jwtService.getAccessExpirationSeconds(),
            userMapper.toProfileResponse(user)
        );
    }
}
