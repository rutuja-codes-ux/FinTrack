package com.fintrack.controller;

import com.fintrack.dto.auth.*;
import com.fintrack.security.SecurityUtils;
import com.fintrack.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "Registration, login, token refresh rotation, and password management")
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    @Operation(summary = "Register a new user account")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request, HttpServletRequest http) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(authService.register(request, http.getHeader("User-Agent"), http.getRemoteAddr()));
    }

    @PostMapping("/login")
    @Operation(summary = "Authenticate and receive access + refresh tokens")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        return ResponseEntity.ok(authService.login(request, http.getHeader("User-Agent"), http.getRemoteAddr()));
    }

    @PostMapping("/guest")
    @Operation(summary = "Start an isolated temporary 24-hour guest session with realistic preloaded records")
    public ResponseEntity<AuthResponse> startGuest(
        @RequestParam(defaultValue = "USD") String currency,
        HttpServletRequest http
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(authService.createGuestSession(currency, http.getHeader("User-Agent"), http.getRemoteAddr()));
    }

    @PostMapping("/guest/upgrade")
    @Operation(summary = "Convert an active guest session into a permanent user account while preserving all data")
    public ResponseEntity<AuthResponse> upgradeGuest(
        @Valid @RequestBody GuestUpgradeRequest request,
        HttpServletRequest http
    ) {
        return ResponseEntity.ok(authService.upgradeGuestAccount(
            SecurityUtils.currentUserId(), request, http.getHeader("User-Agent"), http.getRemoteAddr()));
    }

    @PostMapping("/refresh")
    @Operation(summary = "Rotate refresh token and obtain a new access token")
    public ResponseEntity<AuthResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return ResponseEntity.ok(authService.refresh(request));
    }

    @PostMapping("/logout")
    @Operation(summary = "Revoke refresh token(s) and sign out")
    public ResponseEntity<Map<String, String>> logout(@RequestBody(required = false) RefreshTokenRequest request) {
        authService.logout(SecurityUtils.currentUserId(), request);
        return ResponseEntity.ok(Map.of("message", "Logged out successfully"));
    }

    @PostMapping("/change-password")
    @Operation(summary = "Change password for authenticated user")
    public ResponseEntity<Map<String, String>> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(SecurityUtils.currentUserId(), request);
        return ResponseEntity.ok(Map.of("message", "Password updated successfully"));
    }

    @PostMapping("/forgot-password")
    @Operation(summary = "Request a password reset token")
    public ResponseEntity<Map<String, String>> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        authService.forgotPassword(request);
        return ResponseEntity.ok(Map.of("message", "If an account exists for that email, reset instructions have been sent"));
    }

    @PostMapping("/reset-password")
    @Operation(summary = "Reset password using a reset token")
    public ResponseEntity<Map<String, String>> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request);
        return ResponseEntity.ok(Map.of("message", "Password has been reset successfully"));
    }
}
