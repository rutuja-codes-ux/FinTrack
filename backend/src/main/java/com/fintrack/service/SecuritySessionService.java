package com.fintrack.service;

import com.fintrack.domain.entity.RefreshToken;
import com.fintrack.domain.entity.User;
import com.fintrack.dto.finance.Phase6Dtos;
import com.fintrack.exception.ResourceNotFoundException;
import com.fintrack.repository.RefreshTokenRepository;
import com.fintrack.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Manages active device sessions, PIN app lock, and WebAuthn biometric credential enrollment.
 */
@Service
@RequiredArgsConstructor
public class SecuritySessionService {

    private final UserService userService;
    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional(readOnly = true)
    public Phase6Dtos.SecurityStatusResponse getStatus(UUID userId) {
        User user = userService.getUserOrThrow(userId);
        return new Phase6Dtos.SecurityStatusResponse(
            user.getPinHash() != null && !user.getPinHash().isBlank(),
            user.getWebauthnCredentialId() != null && !user.getWebauthnCredentialId().isBlank(),
            user.getAutoLockMinutes()
        );
    }

    @Transactional(readOnly = true)
    public List<Phase6Dtos.SessionInfoResponse> listSessions(UUID userId) {
        return refreshTokenRepository.findByUserIdAndRevokedFalseOrderByCreatedAtDesc(userId).stream()
            .map(rt -> new Phase6Dtos.SessionInfoResponse(
                rt.getId(),
                rt.getDeviceLabel() != null ? rt.getDeviceLabel() : "Web Browser Session",
                rt.getIpAddress() != null ? rt.getIpAddress() : "Unknown",
                rt.getCreatedAt(),
                rt.getLastUsedAt() != null ? rt.getLastUsedAt() : rt.getCreatedAt(),
                rt.getExpiresAt()
            ))
            .toList();
    }

    @Transactional
    public void revokeSession(UUID userId, UUID sessionId) {
        RefreshToken token = refreshTokenRepository.findByIdAndUserId(sessionId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Session not found"));
        token.setRevoked(true);
        refreshTokenRepository.save(token);
    }

    @Transactional
    public Phase6Dtos.SecurityStatusResponse setPin(UUID userId, Phase6Dtos.SetPinRequest req) {
        User user = userService.getUserOrThrow(userId);
        user.setPinHash(passwordEncoder.encode(req.pin()));
        if (req.autoLockMinutes() != null) {
            user.setAutoLockMinutes(req.autoLockMinutes());
        }
        userRepository.save(user);
        return getStatus(userId);
    }

    @Transactional(readOnly = true)
    public boolean verifyPin(UUID userId, String rawPin) {
        User user = userService.getUserOrThrow(userId);
        return user.getPinHash() != null && passwordEncoder.matches(rawPin, user.getPinHash());
    }

    @Transactional
    public Phase6Dtos.SecurityStatusResponse enrollWebAuthn(UUID userId, Phase6Dtos.WebAuthnEnrollRequest req) {
        User user = userService.getUserOrThrow(userId);
        user.setWebauthnCredentialId(req.credentialId());
        user.setWebauthnPublicKey(req.publicKey());
        userRepository.save(user);
        return getStatus(userId);
    }
}
