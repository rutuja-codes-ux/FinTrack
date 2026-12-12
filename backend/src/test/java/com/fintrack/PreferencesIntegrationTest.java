package com.fintrack;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintrack.dto.auth.RegisterRequest;
import com.fintrack.dto.user.UserPreferencesDto;
import com.fintrack.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PreferencesIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;

    @BeforeEach
    void clean() {
        userRepository.deleteAll();
    }

    @Test
    void getUpdateAndValidateUserPreferences() throws Exception {
        MvcResult reg = mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new RegisterRequest("Maya Lin", "maya@fintrack.io", "Password123!", "INR"))))
            .andExpect(status().isCreated())
            .andReturn();
        String token = objectMapper.readTree(reg.getResponse().getContentAsString()).get("accessToken").asText();

        // 1. Default preferences created on first GET
        mockMvc.perform(get("/api/v1/users/me/preferences")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.preset").value("balanced"))
            .andExpect(jsonPath("$.blurIntensity").value(24))
            .andExpect(jsonPath("$.liquidGlassEnabled").value(true));

        // 2. Update to Crystal preset with AMOLED theme and fixed angle light source
        UserPreferencesDto updated = new UserPreferencesDto(
            true, "crystal", 38, new BigDecimal("0.34"), 26, 200,
            new BigDecimal("1.08"), new BigDecimal("0.85"), "fixed", 45,
            true, "animated", "ocean", "emerald", "pill", "amoled",
            "reduced", false, "high", false, true, true, true
        );

        mockMvc.perform(put("/api/v1/users/me/preferences")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(updated)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.preset").value("crystal"))
            .andExpect(jsonPath("$.blurIntensity").value(38))
            .andExpect(jsonPath("$.theme").value("amoled"))
            .andExpect(jsonPath("$.accentColor").value("emerald"))
            .andExpect(jsonPath("$.applyToReports").value(true));

        // 3. Verify top-level profile reflects synchronized theme and accent
        mockMvc.perform(get("/api/v1/users/me")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.themePreference").value("amoled"))
            .andExpect(jsonPath("$.accentColor").value("emerald"));

        // 4. Reject invalid blur > 60
        UserPreferencesDto invalid = new UserPreferencesDto(
            true, "custom", 99, new BigDecimal("0.50"), 18, 175,
            new BigDecimal("1.04"), new BigDecimal("0.65"), "pointer", 135,
            true, "budget_reactive", "aurora", "indigo", "rounded", "system",
            "full", true, "auto", false, false, false, false
        );

        mockMvc.perform(put("/api/v1/users/me/preferences")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(invalid)))
            .andExpect(status().isBadRequest());
    }
}
