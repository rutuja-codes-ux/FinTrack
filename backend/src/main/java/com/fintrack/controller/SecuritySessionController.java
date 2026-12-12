package com.fintrack.controller;

import com.fintrack.dto.finance.Phase6Dtos;
import com.fintrack.security.SecurityUtils;
import com.fintrack.service.SecuritySessionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/security")
@RequiredArgsConstructor
@Tag(name = "Privacy & App Lock", description = "PIN lock, WebAuthn biometric enrollment, and active device session manager")
public class SecuritySessionController {

    private final SecuritySessionService service;

    @GetMapping("/status")
    @Operation(summary = "Check PIN and biometric lock configuration")
    public ResponseEntity<Phase6Dtos.SecurityStatusResponse> status() {
        return ResponseEntity.ok(service.getStatus(SecurityUtils.currentUserId()));
    }

    @GetMapping("/sessions")
    @Operation(summary = "List active device sessions")
    public ResponseEntity<List<Phase6Dtos.SessionInfoResponse>> sessions() {
        return ResponseEntity.ok(service.listSessions(SecurityUtils.currentUserId()));
    }

    @DeleteMapping("/sessions/{id}")
    @Operation(summary = "Revoke a specific device session")
    public ResponseEntity<Void> revokeSession(@PathVariable UUID id) {
        service.revokeSession(SecurityUtils.currentUserId(), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/pin")
    @Operation(summary = "Configure app-lock PIN and auto-lock inactivity timeout")
    public ResponseEntity<Phase6Dtos.SecurityStatusResponse> setPin(@Valid @RequestBody Phase6Dtos.SetPinRequest req) {
        return ResponseEntity.ok(service.setPin(SecurityUtils.currentUserId(), req));
    }

    @PostMapping("/pin/verify")
    @Operation(summary = "Verify app-lock PIN")
    public ResponseEntity<Map<String, Boolean>> verifyPin(@Valid @RequestBody Phase6Dtos.VerifyPinRequest req) {
        return ResponseEntity.ok(Map.of("valid", service.verifyPin(SecurityUtils.currentUserId(), req.pin())));
    }

    @PostMapping("/webauthn/register")
    @Operation(summary = "Register WebAuthn biometric credential metadata")
    public ResponseEntity<Phase6Dtos.SecurityStatusResponse> registerWebAuthn(
        @Valid @RequestBody Phase6Dtos.WebAuthnEnrollRequest req
    ) {
        return ResponseEntity.ok(service.enrollWebAuthn(SecurityUtils.currentUserId(), req));
    }
}
