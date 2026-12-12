package com.fintrack;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintrack.domain.enums.PaymentMethod;
import com.fintrack.domain.enums.TransactionType;
import com.fintrack.dto.auth.RegisterRequest;
import com.fintrack.dto.finance.Phase6Dtos;
import com.fintrack.dto.split.SplitDtos;
import com.fintrack.dto.transaction.TransactionRequest;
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
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase6SplitsTaxPrivacyIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;

    @BeforeEach
    void clean() {
        userRepository.deleteAll();
    }

    @Test
    void splits20TaxHelperSessionsAndAppLockFlow() throws Exception {
        MvcResult regRes = mockMvc.perform(post("/api/v1/auth/register")
                .header("User-Agent", "FinTrack-Desktop/1.0")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new RegisterRequest("Vikram Nair", "vikram@fintrack.io", "Password123!", "INR"))))
            .andExpect(status().isCreated())
            .andReturn();
        String token = objectMapper.readTree(regRes.getResponse().getContentAsString()).get("accessToken").asText();

        JsonNode accounts = objectMapper.readTree(mockMvc.perform(get("/api/v1/accounts")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString()).get("accounts");
        UUID accountId = UUID.fromString(accounts.get(0).get("id").asText());

        JsonNode categories = objectMapper.readTree(mockMvc.perform(get("/api/v1/categories")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString());
        UUID catId = UUID.fromString(categories.get(0).get("id").asText());

        // 1. Splits 2.0: percent split, minimal settle-up suggestions + UPI link + settlement history
        MvcResult grpRes = mockMvc.perform(post("/api/v1/splits/groups")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new SplitDtos.CreateGroupRequest("Goa Trip", "Villa & Food", "INR", List.of("Arjun", "Meera")))))
            .andExpect(status().isCreated()).andReturn();
        UUID groupId = UUID.fromString(objectMapper.readTree(grpRes.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(post("/api/v1/splits/groups/" + groupId + "/expenses")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new SplitDtos.CreateExpenseRequest(
                    "Beach Villa", new BigDecimal("10000"), "You", LocalDate.now(), "PERCENT",
                    null, Map.of("You", new BigDecimal("40"), "Arjun", new BigDecimal("30"), "Meera", new BigDecimal("30"))))))
            .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/splits/groups").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].suggestions.length()").value(2))
            .andExpect(jsonPath("$[0].suggestions[0].upiDeepLink").isString());

        mockMvc.perform(post("/api/v1/splits/groups/" + groupId + "/settle-transfer")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new Phase6Dtos.RecordSettlementRequest("Arjun", "You", new BigDecimal("3000"), "arjun@upi"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$..settlementHistory.length()").value(1));

        // 2. India Tax Helper: 80C tagged transaction + summary + CSV export
        mockMvc.perform(post("/api/v1/transactions")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new TransactionRequest(
                    accountId, null, catId, TransactionType.EXPENSE,
                    new BigDecimal("50000"), "INR", PaymentMethod.BANK_TRANSFER,
                    LocalDate.now(), "PPF Deposit", null, List.of("tax"), "80C", true, "{\"v\":1}"))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.taxTag").value("80C"))
            .andExpect(jsonPath("$.encrypted").value(true));

        mockMvc.perform(get("/api/v1/tax/summary").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalTaggedDeductions").value(50000.0));

        byte[] taxCsv = mockMvc.perform(get("/api/v1/tax/export").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(taxCsv, StandardCharsets.UTF_8)).contains("80C");

        // 3. Privacy & App Lock: PIN, WebAuthn metadata, and Sessions list/revoke
        mockMvc.perform(post("/api/v1/security/pin")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new Phase6Dtos.SetPinRequest("1234", 10))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.pinConfigured").value(true));

        mockMvc.perform(post("/api/v1/security/pin/verify")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new Phase6Dtos.VerifyPinRequest("1234"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.valid").value(true));

        mockMvc.perform(post("/api/v1/security/webauthn/register")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new Phase6Dtos.WebAuthnEnrollRequest("cred-123", "pub-xyz"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.biometricConfigured").value(true));

        MvcResult sessionsRes = mockMvc.perform(get("/api/v1/security/sessions").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andReturn();
        UUID sessionId = UUID.fromString(objectMapper.readTree(sessionsRes.getResponse().getContentAsString()).get(0).get("id").asText());

        mockMvc.perform(delete("/api/v1/security/sessions/" + sessionId).header("Authorization", "Bearer " + token))
            .andExpect(status().isNoContent());
    }
}
