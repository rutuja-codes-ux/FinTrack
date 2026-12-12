package com.fintrack.service;

import com.fintrack.domain.entity.User;
import com.fintrack.dto.auth.DeleteAccountRequest;
import com.fintrack.dto.auth.UpdateProfileRequest;
import com.fintrack.dto.auth.UserProfileResponse;
import com.fintrack.exception.BadRequestException;
import com.fintrack.exception.ForbiddenException;
import com.fintrack.exception.ResourceNotFoundException;
import com.fintrack.mapper.UserMapper;
import com.fintrack.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Manages authenticated user profile preferences and account deletion.
 */
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;

    @Transactional(readOnly = true)
    public User getUserOrThrow(UUID userId) {
        return userRepository.findById(userId)
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(UUID userId) {
        return userMapper.toProfileResponse(getUserOrThrow(userId));
    }

    @Transactional(readOnly = true)
    public void requireNonGuest(UUID userId, String actionDescription) {
        User user = getUserOrThrow(userId);
        if (user.isGuest()) {
            throw new ForbiddenException(
                "You're using a guest session. Create an account to " + actionDescription + "."
            );
        }
    }

    @Transactional
    public UserProfileResponse updateProfile(UUID userId, UpdateProfileRequest request) {
        User user = getUserOrThrow(userId);
        if (request.fullName() != null && !request.fullName().isBlank()) {
            user.setFullName(request.fullName().trim());
        }
        if (request.defaultCurrency() != null) {
            user.setDefaultCurrency(request.defaultCurrency().toUpperCase());
        }
        if (request.themePreference() != null) {
            user.setThemePreference(request.themePreference());
        }
        if (request.accentColor() != null) {
            user.setAccentColor(request.accentColor());
        }
        if (request.onboardingCompleted() != null) {
            user.setOnboardingCompleted(request.onboardingCompleted());
        }
        if (request.monthlyBudgetLimit() != null) {
            user.setMonthlyBudgetLimit(request.monthlyBudgetLimit());
        }
        return userMapper.toProfileResponse(userRepository.save(user));
    }

    @Transactional
    public void deleteAccount(UUID userId, DeleteAccountRequest request) {
        User user = getUserOrThrow(userId);
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BadRequestException("Password verification failed");
        }
        userRepository.delete(user);
    }
}
