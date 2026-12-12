package com.fintrack;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintrack.domain.enums.AccountType;
import com.fintrack.domain.enums.CategoryType;
import com.fintrack.domain.enums.PaymentMethod;
import com.fintrack.domain.enums.RecurrenceFrequency;
import com.fintrack.domain.enums.TransactionType;
import com.fintrack.dto.account.AccountRequest;
import com.fintrack.dto.auth.ForgotPasswordRequest;
import com.fintrack.dto.auth.RefreshTokenRequest;
import com.fintrack.dto.auth.RegisterRequest;
import com.fintrack.dto.auth.UpdateProfileRequest;
import com.fintrack.dto.budget.BudgetRequest;
import com.fintrack.dto.category.CategoryRequest;
import com.fintrack.dto.goal.GoalRequest;
import com.fintrack.dto.recurring.RecurringRuleRequest;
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
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CrudEdgeCasesIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;

    @BeforeEach
    void clean() {
        userRepository.deleteAll();
    }

    @Test
    void coversUpdatesDeletesValidationAndAnalyticsOutliers() throws Exception {
        MvcResult regRes = mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new RegisterRequest("Samira Khan", "samira@fintrack.io", "Password123!", "USD"))))
            .andExpect(status().isCreated())
            .andReturn();
        JsonNode regJson = objectMapper.readTree(regRes.getResponse().getContentAsString());
        String token = regJson.get("accessToken").asText();
        String refresh = regJson.get("refreshToken").asText();

        // Currencies & Profile update
        mockMvc.perform(get("/api/v1/currencies").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].code").value("USD"));

        mockMvc.perform(patch("/api/v1/users/me")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new UpdateProfileRequest("Samira K.", "USD", "dark", "emerald", true, new BigDecimal("2500.00")))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.themePreference").value("dark"));

        // Validation error format check (400 with fieldErrors)
        mockMvc.perform(post("/api/v1/categories")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fieldErrors.name").isNotEmpty());

        // Category update & delete
        MvcResult catRes = mockMvc.perform(post("/api/v1/categories")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new CategoryRequest("Pets", CategoryType.EXPENSE, "paw", "#F59E0B"))))
            .andExpect(status().isCreated()).andReturn();
        UUID catId = UUID.fromString(objectMapper.readTree(catRes.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(put("/api/v1/categories/" + catId)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new CategoryRequest("Pet Care", CategoryType.EXPENSE, "heart", "#EF4444"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("Pet Care"));

        // Account update & archive
        MvcResult accRes = mockMvc.perform(post("/api/v1/accounts")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new AccountRequest("Travel Card", AccountType.CARD, new BigDecimal("500.00"), "EUR", "#0EA5E9", "credit-card", false))))
            .andExpect(status().isCreated()).andReturn();
        UUID accId = UUID.fromString(objectMapper.readTree(accRes.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(put("/api/v1/accounts/" + accId)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new AccountRequest("Travel Visa", AccountType.CARD, new BigDecimal("600.00"), "EUR", "#0EA5E9", "credit-card", false))))
            .andExpect(status().isOk());

        // Create multiple transactions across last month & current month to trigger MoM + outlier insights
        LocalDate today = LocalDate.now();
        LocalDate lastMonth = today.minusMonths(1).withDayOfMonth(10);
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/transactions")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(new TransactionRequest(
                        accId, null, catId, TransactionType.EXPENSE,
                        new BigDecimal("20.00"), "USD", PaymentMethod.CARD,
                        lastMonth, "Pet Store", "Routine", List.of("pets")))))
                .andExpect(status().isCreated());
        }
        MvcResult txRes = mockMvc.perform(post("/api/v1/transactions")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new TransactionRequest(
                    accId, null, catId, TransactionType.EXPENSE,
                    new BigDecimal("350.00"), "USD", PaymentMethod.CARD,
                    today, "Emergency Vet", "Checkup", List.of("vet")))))
            .andExpect(status().isCreated()).andReturn();
        UUID txId = UUID.fromString(objectMapper.readTree(txRes.getResponse().getContentAsString()).get("id").asText());

        // Update transaction
        mockMvc.perform(put("/api/v1/transactions/" + txId)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new TransactionRequest(
                    accId, null, catId, TransactionType.EXPENSE,
                    new BigDecimal("400.00"), "USD", PaymentMethod.CARD,
                    today, "Emergency Vet Clinic", "Updated", List.of("vet")))))
            .andExpect(status().isOk());

        // Budget update & delete
        MvcResult bRes = mockMvc.perform(post("/api/v1/budgets")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new BudgetRequest(catId, today.getMonthValue(), today.getYear(), new BigDecimal("200.00")))))
            .andExpect(status().isCreated()).andReturn();
        UUID budgetId = UUID.fromString(objectMapper.readTree(bRes.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(put("/api/v1/budgets/" + budgetId)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new BudgetRequest(catId, today.getMonthValue(), today.getYear(), new BigDecimal("600.00")))))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/analytics/spending").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.smartInsights").isArray());

        // Recurring update, upcoming, delete
        MvcResult recRes = mockMvc.perform(post("/api/v1/recurring")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RecurringRuleRequest(
                    accId, catId, "Pet Insurance", TransactionType.EXPENSE,
                    new BigDecimal("35.00"), "USD", PaymentMethod.CARD,
                    RecurrenceFrequency.MONTHLY, today.plusDays(2), null, true, true, null))))
            .andExpect(status().isCreated()).andReturn();
        UUID recId = UUID.fromString(objectMapper.readTree(recRes.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(get("/api/v1/recurring/upcoming?days=5").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(put("/api/v1/recurring/" + recId)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RecurringRuleRequest(
                    accId, catId, "Pet Insurance Plus", TransactionType.EXPENSE,
                    new BigDecimal("40.00"), "USD", PaymentMethod.CARD,
                    RecurrenceFrequency.MONTHLY, today.plusDays(2), null, true, true, null))))
            .andExpect(status().isOk());

        mockMvc.perform(delete("/api/v1/recurring/" + recId).header("Authorization", "Bearer " + token))
            .andExpect(status().isNoContent());

        // Goal update & delete
        MvcResult gRes = mockMvc.perform(post("/api/v1/goals")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new GoalRequest(
                    "Vacation", new BigDecimal("2000.00"), BigDecimal.ZERO, "USD", today.plusMonths(6), "Travel", "#6366F1", "plane"))))
            .andExpect(status().isCreated()).andReturn();
        UUID goalId = UUID.fromString(objectMapper.readTree(gRes.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(put("/api/v1/goals/" + goalId)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new GoalRequest(
                    "Europe Vacation", new BigDecimal("2500.00"), BigDecimal.ZERO, "USD", today.plusMonths(6), "Travel", "#6366F1", "plane"))))
            .andExpect(status().isOk());

        mockMvc.perform(delete("/api/v1/goals/" + goalId).header("Authorization", "Bearer " + token))
            .andExpect(status().isNoContent());

        mockMvc.perform(delete("/api/v1/budgets/" + budgetId).header("Authorization", "Bearer " + token))
            .andExpect(status().isNoContent());

        // Forgot password & Logout
        mockMvc.perform(post("/api/v1/auth/forgot-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new ForgotPasswordRequest("samira@fintrack.io"))))
            .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/logout")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RefreshTokenRequest(refresh))))
            .andExpect(status().isOk());

        // Account archive & Swagger API docs reachable
        mockMvc.perform(delete("/api/v1/accounts/" + accId).header("Authorization", "Bearer " + token))
            .andExpect(status().isNoContent());
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
    }
}
