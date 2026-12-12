package com.fintrack.controller;

import com.fintrack.dto.auth.DeleteAccountRequest;
import com.fintrack.dto.auth.UpdateProfileRequest;
import com.fintrack.dto.auth.UserProfileResponse;
import com.fintrack.dto.user.UserPreferencesDto;
import com.fintrack.security.SecurityUtils;
import com.fintrack.service.UserPreferencesService;
import com.fintrack.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
@Tag(name = "Users", description = "Authenticated user profile and account lifecycle")
public class UserController {

    private final UserService userService;
    private final UserPreferencesService preferencesService;

    @GetMapping("/me")
    @Operation(summary = "Get current authenticated user profile")
    public ResponseEntity<UserProfileResponse> getMe() {
        return ResponseEntity.ok(userService.getProfile(SecurityUtils.currentUserId()));
    }

    @PatchMapping("/me")
    @Operation(summary = "Update user profile preferences")
    public ResponseEntity<UserProfileResponse> updateMe(@Valid @RequestBody UpdateProfileRequest request) {
        return ResponseEntity.ok(userService.updateProfile(SecurityUtils.currentUserId(), request));
    }

    @GetMapping("/me/preferences")
    @Operation(summary = "Get LiquidGlass appearance, motion, accessibility, and report rendering preferences")
    public ResponseEntity<UserPreferencesDto> getPreferences() {
        return ResponseEntity.ok(preferencesService.getPreferences(SecurityUtils.currentUserId()));
    }

    @PutMapping("/me/preferences")
    @Operation(summary = "Update LiquidGlass appearance and accessibility preferences")
    public ResponseEntity<UserPreferencesDto> updatePreferences(@Valid @RequestBody UserPreferencesDto request) {
        return ResponseEntity.ok(preferencesService.updatePreferences(SecurityUtils.currentUserId(), request));
    }

    @DeleteMapping("/me")
    @Operation(summary = "Permanently delete user account and all personal data")
    public ResponseEntity<Map<String, String>> deleteMe(@Valid @RequestBody DeleteAccountRequest request) {
        userService.deleteAccount(SecurityUtils.currentUserId(), request);
        return ResponseEntity.ok(Map.of("message", "Account deleted permanently"));
    }
}
