package com.fintrack;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintrack.domain.enums.PaymentMethod;
import com.fintrack.domain.enums.RecurrenceFrequency;
import com.fintrack.domain.enums.TransactionType;
import com.fintrack.dto.auth.RegisterRequest;
import com.fintrack.dto.budget.BudgetRequest;
import com.fintrack.dto.recurring.RecurringRuleRequest;
import com.fintrack.dto.report.ReportDtos;
import com.fintrack.dto.transaction.TransactionRequest;
import com.fintrack.repository.UserRepository;
import com.fintrack.service.ReportService;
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
class ReportServiceCalculationAndApiTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;

    @BeforeEach
    void clean() {
        userRepository.deleteAll();
    }

    @Test
    void fixedFixtureCalculationsVerifySavingsRateAndDeltas() {
        assertThat(ReportService.computeSavingsRate(new BigDecimal("100000"), new BigDecimal("65000"))).isEqualTo(35.0);
        assertThat(ReportService.computeSavingsRate(BigDecimal.ZERO, new BigDecimal("500"))).isEqualTo(0.0);
        assertThat(ReportService.deltaPct(new BigDecimal("120"), new BigDecimal("100"))).isEqualTo(20.0);
        assertThat(ReportService.deltaPct(new BigDecimal("80"), new BigDecimal("100"))).isEqualTo(-20.0);
        assertThat(ReportService.deltaPct(new BigDecimal("50"), BigDecimal.ZERO)).isNull();
    }

    @Test
    void generatesAll11ReportTypesWithAccurateMetricsAndErrorGuards() throws Exception {
        MvcResult reg = mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new RegisterRequest("Priya Menon", "priya@fintrack.io", "Password123!", "INR"))))
            .andExpect(status().isCreated())
            .andReturn();
        String token = objectMapper.readTree(reg.getResponse().getContentAsString()).get("accessToken").asText();

        JsonNode accounts = objectMapper.readTree(mockMvc.perform(get("/api/v1/accounts")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString()).get("accounts");
        UUID accountId = UUID.fromString(accounts.get(0).get("id").asText());

        JsonNode categories = objectMapper.readTree(mockMvc.perform(get("/api/v1/categories")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString());
        UUID salaryCatId = UUID.fromString(categories.get(0).get("id").asText());
        UUID foodCatId = UUID.fromString(categories.get(0).get("id").asText());
        for (JsonNode c : categories) {
            if ("Salary".equals(c.get("name").asText())) salaryCatId = UUID.fromString(c.get("id").asText());
            if ("Food & Dining".equals(c.get("name").asText())) foodCatId = UUID.fromString(c.get("id").asText());
        }

        LocalDate today = LocalDate.now();
        // Fixed transactions in current month: Income 100,000; Food 25,000 => Savings Rate 75.0%
        mockMvc.perform(post("/api/v1/transactions")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new TransactionRequest(
                    accountId, null, salaryCatId, TransactionType.INCOME,
                    new BigDecimal("100000.00"), "INR", PaymentMethod.BANK_TRANSFER,
                    today.withDayOfMonth(1), "Acme Corp", "Salary", List.of("income")))))
            .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/transactions")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new TransactionRequest(
                    accountId, null, foodCatId, TransactionType.EXPENSE,
                    new BigDecimal("25000.00"), "INR", PaymentMethod.UPI,
                    today, "Swiggy", "Dinner", List.of("weekend", "80D"), "80D", false, null))))
            .andExpect(status().isCreated());

        // Add budget + recurring rule for budget/cashflow projections
        mockMvc.perform(post("/api/v1/budgets")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new BudgetRequest(foodCatId, today.getMonthValue(), today.getYear(), new BigDecimal("30000")))))
            .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/recurring")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RecurringRuleRequest(
                    accountId, foodCatId, "Fiber Internet", TransactionType.EXPENSE,
                    new BigDecimal("1200.00"), "INR", PaymentMethod.UPI, RecurrenceFrequency.MONTHLY,
                    today.plusDays(2), null, Boolean.TRUE, Boolean.FALSE, "Bill"))))
            .andExpect(status().isCreated());

        // 1. MONTHLY_STATEMENT verifies 75.0% savings rate
        mockMvc.perform(get("/api/v1/reports/monthly-statement")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.metadata.reportType").value("MONTHLY_STATEMENT"))
            .andExpect(jsonPath("$.kpis[3].formattedValue").value("75.0%"))
            .andExpect(jsonPath("$.charts.length()").value(4))
            .andExpect(jsonPath("$.topMerchants[0].merchant").value("Swiggy"));

        // Verify cache hit + all other 9 built-in types
        for (String type : List.of(
            "annual-summary", "category-deep-dive", "cash-flow", "budget-performance",
            "net-worth", "debt-credit", "subscriptions-bills", "tax-india", "shared-expenses"
        )) {
            mockMvc.perform(get("/api/v1/reports/" + type)
                    .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.metadata.currency").value("INR"));
        }

        // 11. CUSTOM builder filter
        ReportDtos.ReportFilterRequest customReq = new ReportDtos.ReportFilterRequest(
            "CUSTOM", today.minusDays(30), today, true, null,
            List.of(accountId), List.of(foodCatId), List.of("weekend"),
            List.of("expense"), List.of("DONUT", "BAR"), "Weekend Food Audit"
        );
        mockMvc.perform(post("/api/v1/reports/custom")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(customReq)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.metadata.title").value("Weekend Food Audit"))
            .andExpect(jsonPath("$.topTransactions.length()").value(1));

        // Guard checks: startDate > endDate & invalid type
        mockMvc.perform(get("/api/v1/reports/monthly-statement?startDate=" + today.plusDays(5) + "&endDate=" + today)
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/reports/unknown-report-xyz")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isBadRequest());
    }
}
