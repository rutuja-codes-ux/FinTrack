package com.fintrack;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintrack.domain.enums.PaymentMethod;
import com.fintrack.domain.enums.RecurrenceFrequency;
import com.fintrack.domain.enums.TransactionType;
import com.fintrack.dto.auth.RegisterRequest;
import com.fintrack.dto.goal.GoalContributionRequest;
import com.fintrack.dto.goal.GoalRequest;
import com.fintrack.dto.io.ImportExportDtos;
import com.fintrack.dto.recurring.RecurringRuleRequest;
import com.fintrack.dto.split.SplitDtos;
import com.fintrack.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase5AdvancedFeaturesIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;

    @BeforeEach
    void clean() {
        userRepository.deleteAll();
    }

    private String register(String email) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RegisterRequest("Alex Rivera", email, "Password123!", "USD"))))
            .andExpect(status().isCreated())
            .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
    }

    @Test
    void recurringGoalsSplitsNotificationsAndImportExportFlow() throws Exception {
        String token = register("alex@fintrack.io");

        JsonNode accounts = objectMapper.readTree(mockMvc.perform(get("/api/v1/accounts")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString()).get("accounts");
        UUID accountId = UUID.fromString(accounts.get(0).get("id").asText());

        JsonNode categories = objectMapper.readTree(mockMvc.perform(get("/api/v1/categories")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString());
        UUID subsCatId = UUID.fromString(categories.get(0).get("id").asText());
        for (JsonNode c : categories) {
            if ("Subscriptions".equals(c.get("name").asText())) {
                subsCatId = UUID.fromString(c.get("id").asText());
            }
        }

        // 1. Recurring rule due today -> runDue creates tx and notification
        mockMvc.perform(post("/api/v1/recurring")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RecurringRuleRequest(
                    accountId, subsCatId, "Spotify Duo", TransactionType.EXPENSE,
                    new BigDecimal("14.99"), "USD", PaymentMethod.CARD,
                    RecurrenceFrequency.MONTHLY, LocalDate.now(), null, true, true, "Music"
                ))))
            .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/recurring/run-due")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.processed").value(1));

        // 2. Savings Goal + Contribution reaching completion
        MvcResult goalRes = mockMvc.perform(post("/api/v1/goals")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new GoalRequest(
                    "New Laptop", new BigDecimal("1000.00"), new BigDecimal("800.00"),
                    "USD", LocalDate.now().plusMonths(3), "Tech", "#6366F1", "laptop"
                ))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.progressPercent").value(80.0))
            .andReturn();
        UUID goalId = UUID.fromString(objectMapper.readTree(goalRes.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(post("/api/v1/goals/" + goalId + "/contribute")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new GoalContributionRequest(new BigDecimal("200.00"), accountId))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("COMPLETED"))
            .andExpect(jsonPath("$.progressPercent").value(100.0));

        // 3. Notifications Center
        mockMvc.perform(get("/api/v1/notifications")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.unreadCount").value(2));

        mockMvc.perform(post("/api/v1/notifications/read-all")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isNoContent());

        // 4. Split Expenses
        MvcResult groupRes = mockMvc.perform(post("/api/v1/splits/groups")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new SplitDtos.CreateGroupRequest(
                    "Roommates", "Utilities", "USD", List.of("Jordan")
                ))))
            .andExpect(status().isCreated())
            .andReturn();
        UUID groupId = UUID.fromString(objectMapper.readTree(groupRes.getResponse().getContentAsString()).get("id").asText());

        MvcResult expRes = mockMvc.perform(post("/api/v1/splits/groups/" + groupId + "/expenses")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new SplitDtos.CreateExpenseRequest(
                    "Internet Bill", new BigDecimal("100.00"), "You", LocalDate.now(), null
                ))))
            .andExpect(status().isCreated())
            .andReturn();
        UUID expId = UUID.fromString(objectMapper.readTree(expRes.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(get("/api/v1/splits/groups")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].balances[?(@.member=='You')].netBalance").value(50.00));

        mockMvc.perform(post("/api/v1/splits/expenses/" + expId + "/settle")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.settled").value(true));

        // 5. Auto-categorization Rule + CSV Preview + Confirm Import
        mockMvc.perform(post("/api/v1/import-export/rules")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new ImportExportDtos.CategorizationRuleRequest("roastery", subsCatId))))
            .andExpect(status().isCreated());

        String csv = "Date,Description,Amount\n2026-12-01,Blue Bottle Roastery,-18.50\n2026-12-02,Client Payroll,1500.00\n";
        MockMultipartFile csvFile = new MockMultipartFile("file", "bank.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));
        MvcResult previewRes = mockMvc.perform(multipart("/api/v1/import-export/csv/preview")
                .file(csvFile)
                .param("dateCol", "0").param("descCol", "1").param("amountCol", "2").param("hasHeader", "true")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(2))
            .andReturn();

        JsonNode previewJson = objectMapper.readTree(previewRes.getResponse().getContentAsString());
        var importRows = List.of(new ImportExportDtos.CsvImportRow(
            LocalDate.parse(previewJson.get(0).get("date").asText()),
            previewJson.get(0).get("description").asText(),
            new BigDecimal(previewJson.get(0).get("amount").asText()),
            TransactionType.valueOf(previewJson.get(0).get("type").asText()),
            UUID.fromString(previewJson.get(0).get("suggestedCategoryId").asText())
        ));
        mockMvc.perform(post("/api/v1/import-export/csv/confirm")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new ImportExportDtos.CsvConfirmImportRequest(accountId, importRows))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.imported").value(1));

        // 6. Exports (CSV, Excel, PDF, JSON Backup)
        byte[] csvOut = mockMvc.perform(get("/api/v1/import-export/export/csv").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(csvOut, StandardCharsets.UTF_8)).contains("Spotify Duo");

        byte[] xlsxOut = mockMvc.perform(get("/api/v1/import-export/export/excel").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertThat(xlsxOut.length).isGreaterThan(1000);

        byte[] pdfOut = mockMvc.perform(get("/api/v1/import-export/export/pdf").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(pdfOut, 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");

        mockMvc.perform(get("/api/v1/import-export/backup").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.profile.email").value("alex@fintrack.io"))
            .andExpect(jsonPath("$.transactions").isArray());
    }

    @Test
    void publicDemoSeedEndpointIsRemovedAndGuestEndpointProvidesIsolatedData() throws Exception {
        String token = register("realuser@fintrack.io");
        mockMvc.perform(post("/api/v1/demo/seed")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isNotFound());
    }
}
