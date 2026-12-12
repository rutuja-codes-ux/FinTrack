package com.fintrack;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintrack.domain.enums.RecurrenceFrequency;
import com.fintrack.dto.auth.RegisterRequest;
import com.fintrack.dto.finance.Phase4Dtos;
import com.fintrack.dto.finance.Phase5Dtos;
import com.fintrack.dto.recurring.RecurringRuleRequest;
import com.fintrack.dto.smart.SmartDtos;
import com.fintrack.dto.split.SplitDtos;
import com.fintrack.repository.UserRepository;
import com.fintrack.service.BillAndSubscriptionService;
import com.fintrack.service.WealthAndDigestService;
import com.fintrack.domain.enums.PaymentMethod;
import com.fintrack.domain.enums.TransactionType;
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
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase8CoverageBoostTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private BillAndSubscriptionService billAndSubscriptionService;
    @Autowired private WealthAndDigestService wealthAndDigestService;

    @BeforeEach
    void clean() {
        userRepository.deleteAll();
    }

    @Test
    void openApiDocsAndRemainingPhase3To6Branches() throws Exception {
        // 1. Verify OpenAPI spec documents all upgraded routes
        String apiDocs = mockMvc.perform(get("/v3/api-docs"))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        JsonNode paths = objectMapper.readTree(apiDocs).get("paths");
        assertThat(paths.has("/api/v1/analytics/safe-to-spend")).isTrue();
        assertThat(paths.has("/api/v1/smart/parse-text")).isTrue();
        assertThat(paths.has("/api/v1/bills")).isTrue();
        assertThat(paths.has("/api/v1/subscriptions/detect")).isTrue();
        assertThat(paths.has("/api/v1/cards-loans/cards")).isTrue();
        assertThat(paths.has("/api/v1/wealth/net-worth")).isTrue();
        assertThat(paths.has("/api/v1/tax/summary")).isTrue();
        assertThat(paths.has("/api/v1/security/status")).isTrue();
        assertThat(paths.has("/api/v1/splits/groups/{groupId}/settle-transfer")).isTrue();
        assertThat(paths.has("/api/v1/users/me/preferences")).isTrue();
        assertThat(paths.has("/api/v1/reports/{type}")).isTrue();
        assertThat(paths.has("/api/v1/reports/custom")).isTrue();
        assertThat(paths.has("/api/v1/reports/{id}/export")).isTrue();
        assertThat(paths.has("/api/v1/reports/templates")).isTrue();
        assertThat(paths.has("/api/v1/reports/schedules")).isTrue();
        assertThat(paths.has("/api/v1/reports/share")).isTrue();

        // Register user
        MvcResult regRes = mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new RegisterRequest("Rohan Desai", "rohan@fintrack.io", "Password123!", "INR"))))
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
        UUID foodCatId = UUID.fromString(categories.get(0).get("id").asText());
        UUID subsCatId = foodCatId;
        for (JsonNode c : categories) {
            if ("Food & Dining".equals(c.get("name").asText())) foodCatId = UUID.fromString(c.get("id").asText());
            if ("Subscriptions".equals(c.get("name").asText())) subsCatId = UUID.fromString(c.get("id").asText());
        }

        // 2. SmartParserController + edge NL / SMS branches
        mockMvc.perform(post("/api/v1/smart/learn-merchant")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new SmartDtos.LearnMerchantRequest("Blue Tokai", foodCatId))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.merchantKey").value("blue tokai"));

        mockMvc.perform(get("/api/v1/smart/merchants")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].merchantKey").value("blue tokai"));

        mockMvc.perform(post("/api/v1/smart/parse-text")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new SmartDtos.ParseTextRequest("Salary credited 95000 neft bank last monday"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.type").value("INCOME"))
            .andExpect(jsonPath("$.paymentMethod").value("BANK_TRANSFER"));

        mockMvc.perform(post("/api/v1/smart/parse-text")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new SmartDtos.ParseTextRequest("Blue Tokai coffee 320 cash day before"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.paymentMethod").value("CASH"))
            .andExpect(jsonPath("$.categoryId").value(foodCatId.toString()));

        mockMvc.perform(post("/api/v1/smart/parse-text")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new SmartDtos.ParseTextRequest("Amazon shopping 1499 visa credit card last friday"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.paymentMethod").value("CARD"));

        mockMvc.perform(post("/api/v1/smart/parse-sms")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new SmartDtos.ParseTextRequest("Acct XX4321 credited with INR 12,500.00 on 08-12-2026 ref refund"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.type").value("INCOME"));

        // 3. Recurring subscription cancel & scheduled bill reminders
        MvcResult ruleRes = mockMvc.perform(post("/api/v1/recurring")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RecurringRuleRequest(
                    accountId, subsCatId, "Hotstar Super", TransactionType.EXPENSE,
                    new BigDecimal("899.00"), "INR", PaymentMethod.CARD, RecurrenceFrequency.YEARLY,
                    LocalDate.now().plusDays(3), null, Boolean.TRUE, Boolean.FALSE, "Annual plan"))))
            .andExpect(status().isCreated())
            .andReturn();
        UUID ruleId = UUID.fromString(objectMapper.readTree(ruleRes.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(get("/api/v1/bills").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk());

        billAndSubscriptionService.scheduledBillReminders();

        mockMvc.perform(post("/api/v1/subscriptions/" + ruleId + "/cancel")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isNoContent());

        // 4. CreditCard pay + delete, Loan create + delete
        MvcResult cardRes = mockMvc.perform(post("/api/v1/cards-loans/cards")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new Phase4Dtos.CreditCardRequest(
                    "HDFC Millennia", "8821", new BigDecimal("100000"), new BigDecimal("15000"),
                    new BigDecimal("15000"), new BigDecimal("750"), 15, LocalDate.now().plusDays(2).getDayOfMonth(),
                    "INR", "#4F46E5", accountId))))
            .andExpect(status().isCreated())
            .andReturn();
        UUID cardId = UUID.fromString(objectMapper.readTree(cardRes.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(post("/api/v1/cards-loans/cards/" + cardId + "/pay")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new Phase4Dtos.CardPaymentRequest(new BigDecimal("5000"), accountId))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.currentBalance").value(10000));

        mockMvc.perform(delete("/api/v1/cards-loans/cards/" + cardId)
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isNoContent());

        MvcResult loanRes = mockMvc.perform(post("/api/v1/cards-loans/loans")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new Phase4Dtos.LoanRequest(
                    "Bike Loan", "ICICI", new BigDecimal("80000"), new BigDecimal("60000"),
                    new BigDecimal("9.5"), 24, null, LocalDate.now().minusMonths(6), LocalDate.now().plusDays(10), "INR"))))
            .andExpect(status().isCreated())
            .andReturn();
        UUID loanId = UUID.fromString(objectMapper.readTree(loanRes.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(delete("/api/v1/cards-loans/loans/" + loanId)
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isNoContent());

        // 5. Wealth asset delete, monthly digest delivery, and scheduled weekly cron
        MvcResult assetRes = mockMvc.perform(post("/api/v1/wealth/assets")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new Phase5Dtos.AssetRequest(
                    "Sovereign Gold Bonds", "GOLD", new BigDecimal("75000"), "INR", "2028 maturity"))))
            .andExpect(status().isCreated())
            .andReturn();
        UUID assetId = UUID.fromString(objectMapper.readTree(assetRes.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(post("/api/v1/wealth/digest/deliver?period=monthly")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.period").value("monthly"));

        wealthAndDigestService.scheduledWeeklyDigest();

        mockMvc.perform(delete("/api/v1/wealth/assets/" + assetId)
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isNoContent());

        // 6. Splits: EXACT mode, validation failure for unknown payer, list/settle/delete expense & delete group
        MvcResult grpRes = mockMvc.perform(post("/api/v1/splits/groups")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new SplitDtos.CreateGroupRequest("Flatmates", "Utilities", "INR", List.of("Kabir")))))
            .andExpect(status().isCreated())
            .andReturn();
        UUID grpId = UUID.fromString(objectMapper.readTree(grpRes.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(post("/api/v1/splits/groups/" + grpId + "/expenses")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new SplitDtos.CreateExpenseRequest(
                    "Invalid", new BigDecimal("100"), "Stranger", LocalDate.now(), "EQUAL", null, null))))
            .andExpect(status().isBadRequest());

        MvcResult expRes = mockMvc.perform(post("/api/v1/splits/groups/" + grpId + "/expenses")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new SplitDtos.CreateExpenseRequest(
                    "Fiber WiFi", new BigDecimal("1200"), "You", LocalDate.now(),
                    Map.of("You", new BigDecimal("500"), "Kabir", new BigDecimal("700"))))))
            .andExpect(status().isCreated())
            .andReturn();
        UUID expId = UUID.fromString(objectMapper.readTree(expRes.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(get("/api/v1/splits/groups/" + grpId + "/expenses")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].description").value("Fiber WiFi"));

        mockMvc.perform(post("/api/v1/splits/expenses/" + expId + "/settle")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.settled").value(true));

        mockMvc.perform(delete("/api/v1/splits/expenses/" + expId)
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isNoContent());

        mockMvc.perform(delete("/api/v1/splits/groups/" + grpId)
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isNoContent());
    }
}
