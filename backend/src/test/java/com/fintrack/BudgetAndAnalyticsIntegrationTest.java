package com.fintrack;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintrack.domain.enums.PaymentMethod;
import com.fintrack.domain.enums.TransactionType;
import com.fintrack.dto.auth.RegisterRequest;
import com.fintrack.dto.budget.BudgetRequest;
import com.fintrack.dto.transaction.TransactionRequest;
import com.fintrack.repository.NotificationRepository;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BudgetAndAnalyticsIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private NotificationRepository notificationRepository;

    @BeforeEach
    void clean() {
        userRepository.deleteAll();
    }

    @Test
    void budgetsTriggerAlertsAndAnalyticsCalculateMetrics() throws Exception {
        MvcResult regRes = mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new RegisterRequest("Nina Patel", "nina@fintrack.io", "Password123!", "USD"))))
            .andExpect(status().isCreated())
            .andReturn();
        JsonNode regJson = objectMapper.readTree(regRes.getResponse().getContentAsString());
        String token = regJson.get("accessToken").asText();
        UUID userId = UUID.fromString(regJson.get("user").get("id").asText());

        // Fetch starter account & categories
        JsonNode accounts = objectMapper.readTree(mockMvc.perform(get("/api/v1/accounts")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString()).get("accounts");
        UUID accountId = UUID.fromString(accounts.get(0).get("id").asText());

        JsonNode categories = objectMapper.readTree(mockMvc.perform(get("/api/v1/categories")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString());

        UUID foodId = null;
        UUID salaryId = null;
        for (JsonNode c : categories) {
            if ("Food & Dining".equals(c.get("name").asText())) foodId = UUID.fromString(c.get("id").asText());
            if ("Salary".equals(c.get("name").asText())) salaryId = UUID.fromString(c.get("id").asText());
        }
        assertThat(foodId).isNotNull();
        assertThat(salaryId).isNotNull();

        LocalDate today = LocalDate.now();
        int month = today.getMonthValue();
        int year = today.getYear();

        // Create Food budget of $500 and Overall budget of $1500
        mockMvc.perform(post("/api/v1/budgets")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new BudgetRequest(foodId, month, year, new BigDecimal("500.00")))))
            .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/budgets")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new BudgetRequest(null, month, year, new BigDecimal("1500.00")))))
            .andExpect(status().isCreated());

        // Log $3000 salary and $420 food expense (84% -> triggers BUDGET_80!)
        mockMvc.perform(post("/api/v1/transactions")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new TransactionRequest(
                    accountId, null, salaryId, TransactionType.INCOME,
                    new BigDecimal("3000.00"), "USD", PaymentMethod.BANK_TRANSFER,
                    today, "Acme Corp", "Monthly salary", List.of("income")))))
            .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/transactions")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new TransactionRequest(
                    accountId, null, foodId, TransactionType.EXPENSE,
                    new BigDecimal("420.00"), "USD", PaymentMethod.CARD,
                    today, "Whole Foods", "Weekly dinner & groceries", List.of("food")))))
            .andExpect(status().isCreated());

        assertThat(notificationRepository.findByUserIdOrderByCreatedAtDesc(userId))
            .anyMatch(n -> n.getType().name().equals("BUDGET_80"));

        // Log another $100 food expense (104% -> triggers BUDGET_100!)
        mockMvc.perform(post("/api/v1/transactions")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new TransactionRequest(
                    accountId, null, foodId, TransactionType.EXPENSE,
                    new BigDecimal("100.00"), "USD", PaymentMethod.CARD,
                    today, "Bistro", "Team lunch", List.of("food")))))
            .andExpect(status().isCreated());

        assertThat(notificationRepository.findByUserIdOrderByCreatedAtDesc(userId))
            .anyMatch(n -> n.getType().name().equals("BUDGET_100"));

        // Verify dashboard endpoint
        mockMvc.perform(get("/api/v1/analytics/dashboard?month=" + month + "&year=" + year)
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.monthlyIncome").value(3000.00))
            .andExpect(jsonPath("$.monthlyExpense").value(520.00))
            .andExpect(jsonPath("$.monthlySavings").value(2480.00))
            .andExpect(jsonPath("$.categoryBreakdown[0].categoryName").value("Food & Dining"))
            .andExpect(jsonPath("$.monthlyTrend.length()").value(6));

        // Verify spending analytics endpoint
        mockMvc.perform(get("/api/v1/analytics/spending?month=" + month + "&year=" + year)
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.monthOverMonth.currentExpense").value(520.00))
            .andExpect(jsonPath("$.monthEndForecast.currentSpend").value(520.00))
            .andExpect(jsonPath("$.weekdayBreakdown.length()").value(7));
    }
}
