package com.fintrack;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintrack.domain.entity.PasswordResetToken;
import com.fintrack.dto.auth.*;
import com.fintrack.repository.*;
import com.fintrack.security.TokenHashUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private AccountRepository accountRepository;
    @Autowired private PasswordResetTokenRepository passwordResetTokenRepository;

    @BeforeEach
    void cleanDb() {
        userRepository.deleteAll();
    }

    @Test
    void registerLoginRefreshRotationAndProfileFlow() throws Exception {
        RegisterRequest reg = new RegisterRequest("Aarav Mehta", "aarav@fintrack.io", "StrongPass123!", "INR");

        MvcResult regResult = mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(reg)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.accessToken").isNotEmpty())
            .andExpect(jsonPath("$.refreshToken").isNotEmpty())
            .andExpect(jsonPath("$.user.email").value("aarav@fintrack.io"))
            .andExpect(jsonPath("$.user.defaultCurrency").value("INR"))
            .andReturn();

        JsonNode regJson = objectMapper.readTree(regResult.getResponse().getContentAsString());
        String accessToken = regJson.get("accessToken").asText();
        String refreshToken = regJson.get("refreshToken").asText();

        var user = userRepository.findByEmailIgnoreCase("aarav@fintrack.io").orElseThrow();
        assertThat(categoryRepository.findByUserIdOrderByTypeAscNameAsc(user.getId())).hasSizeGreaterThanOrEqualTo(15);
        assertThat(accountRepository.findByUserIdOrderByCreatedAtAsc(user.getId())).hasSize(2);

        // Duplicate registration returns 409
        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(reg)))
            .andExpect(status().isConflict());

        // Unauthenticated /users/me returns 401
        mockMvc.perform(get("/api/v1/users/me"))
            .andExpect(status().isUnauthorized());

        // Authenticated /users/me returns profile
        mockMvc.perform(get("/api/v1/users/me")
                .header("Authorization", "Bearer " + accessToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.fullName").value("Aarav Mehta"));

        // Refresh rotates token
        MvcResult refreshRes = mockMvc.perform(post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RefreshTokenRequest(refreshToken))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.refreshToken").isNotEmpty())
            .andReturn();

        String newRefreshToken = objectMapper.readTree(refreshRes.getResponse().getContentAsString())
            .get("refreshToken").asText();
        assertThat(newRefreshToken).isNotEqualTo(refreshToken);

        // Reusing old refresh token triggers replay detection (401) and revokes new refresh token too
        mockMvc.perform(post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RefreshTokenRequest(refreshToken))))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RefreshTokenRequest(newRefreshToken))))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void changeAndResetPasswordAndDeleteAccount() throws Exception {
        RegisterRequest reg = new RegisterRequest("Maya Lin", "maya@fintrack.io", "InitialPass123!", "USD");
        MvcResult regResult = mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(reg)))
            .andExpect(status().isCreated())
            .andReturn();

        String accessToken = objectMapper.readTree(regResult.getResponse().getContentAsString())
            .get("accessToken").asText();

        // Change password
        mockMvc.perform(post("/api/v1/auth/change-password")
                .header("Authorization", "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new ChangePasswordRequest("InitialPass123!", "UpdatedPass456!"))))
            .andExpect(status().isOk());

        // Login with new password succeeds
        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new LoginRequest("maya@fintrack.io", "UpdatedPass456!"))))
            .andExpect(status().isOk());

        // Reset password via token
        var user = userRepository.findByEmailIgnoreCase("maya@fintrack.io").orElseThrow();
        String rawReset = "test-reset-token-123456";
        passwordResetTokenRepository.save(PasswordResetToken.builder()
            .user(user)
            .tokenHash(TokenHashUtil.sha256(rawReset))
            .expiresAt(Instant.now().plus(15, ChronoUnit.MINUTES))
            .build());

        mockMvc.perform(post("/api/v1/auth/reset-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new ResetPasswordRequest(rawReset, "ResetPass789!"))))
            .andExpect(status().isOk());

        // Login with reset password
        MvcResult loginRes = mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new LoginRequest("maya@fintrack.io", "ResetPass789!"))))
            .andExpect(status().isOk())
            .andReturn();
        String newAccess = objectMapper.readTree(loginRes.getResponse().getContentAsString()).get("accessToken").asText();

        // Delete account
        mockMvc.perform(delete("/api/v1/users/me")
                .header("Authorization", "Bearer " + newAccess)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new DeleteAccountRequest("ResetPass789!"))))
            .andExpect(status().isOk());

        assertThat(userRepository.findByEmailIgnoreCase("maya@fintrack.io")).isEmpty();
    }
}
