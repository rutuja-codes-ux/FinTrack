package com.fintrack;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintrack.domain.entity.User;
import com.fintrack.dto.auth.GuestUpgradeRequest;
import com.fintrack.repository.UserRepository;
import com.fintrack.service.AuthService;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class GuestSessionIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private AuthService authService;

    @BeforeEach
    void clean() {
        userRepository.deleteAll();
    }

    @Test
    void guestLifecycleSeedRestrictionsInPlaceUpgradeAnd24hCleanup() throws Exception {
        // 1. Start isolated guest session (no email, isGuest = true, seeded 3 months of records)
        MvcResult guestRes = mockMvc.perform(post("/api/v1/auth/guest?currency=INR"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.user.isGuest").value(true))
            .andExpect(jsonPath("$.user.email").doesNotExist())
            .andExpect(jsonPath("$.user.guestExpiresAt").exists())
            .andReturn();

        String guestJson = guestRes.getResponse().getContentAsString();
        String guestToken = objectMapper.readTree(guestJson).get("accessToken").asText();
        UUID guestId = UUID.fromString(objectMapper.readTree(guestJson).get("user").get("id").asText());

        // Dashboard & transactions are populated with realistic 3-month records
        mockMvc.perform(get("/api/v1/analytics/dashboard")
                .header("Authorization", "Bearer " + guestToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.monthlyIncome").isNumber())
            .andExpect(jsonPath("$.recentTransactions.length()").value(8));

        // 2. Guest feature limits enforced (403 Forbidden on exports, share links, and emails)
        mockMvc.perform(get("/api/v1/import-export/export/csv")
                .header("Authorization", "Bearer " + guestToken))
            .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/reports/share?type=MONTHLY_STATEMENT")
                .header("Authorization", "Bearer " + guestToken))
            .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/reports/MONTHLY_STATEMENT/email")
                .header("Authorization", "Bearer " + guestToken))
            .andExpect(status().isForbidden());

        // 3. Upgrade guest in place -> preserves all guest transactions & enables full exports
        mockMvc.perform(post("/api/v1/auth/guest/upgrade")
                .header("Authorization", "Bearer " + guestToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new GuestUpgradeRequest("upgraded@fintrack.io", "SecurePass123!", "Samira Patel"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.user.isGuest").value(false))
            .andExpect(jsonPath("$.user.email").value("upgraded@fintrack.io"))
            .andExpect(jsonPath("$.user.fullName").value("Samira Patel"));

        mockMvc.perform(get("/api/v1/analytics/dashboard")
                .header("Authorization", "Bearer " + guestToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.recentTransactions.length()").value(8));

        mockMvc.perform(get("/api/v1/import-export/export/csv")
                .header("Authorization", "Bearer " + guestToken))
            .andExpect(status().isOk());

        // 4. Verify 24h expired guest cleanup removes expired guests only (never upgraded users!)
        MvcResult g2Res = mockMvc.perform(post("/api/v1/auth/guest"))
            .andExpect(status().isCreated())
            .andReturn();
        UUID g2Id = UUID.fromString(objectMapper.readTree(g2Res.getResponse().getContentAsString()).get("user").get("id").asText());
        User expiredGuest = userRepository.findById(g2Id).orElseThrow();
        expiredGuest.setGuestExpiresAt(Instant.now().minus(1, ChronoUnit.HOURS));
        userRepository.save(expiredGuest);

        int cleaned = authService.cleanupExpiredGuests();
        assertThat(cleaned).isEqualTo(1);
        assertThat(userRepository.findById(g2Id)).isEmpty();
        assertThat(userRepository.findById(guestId)).isPresent();
    }
}
