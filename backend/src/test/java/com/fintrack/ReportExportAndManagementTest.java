package com.fintrack;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintrack.domain.enums.PaymentMethod;
import com.fintrack.domain.enums.TransactionType;
import com.fintrack.dto.auth.RegisterRequest;
import com.fintrack.dto.report.ReportDtos;
import com.fintrack.dto.transaction.TransactionRequest;
import com.fintrack.repository.UserRepository;
import com.fintrack.service.ReportManagementService;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.ByteArrayInputStream;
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
class ReportExportAndManagementTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private ReportManagementService managementService;

    @BeforeEach
    void clean() {
        userRepository.deleteAll();
    }

    @Test
    void exportsPdfExcelCsvAndManagesTemplatesSchedulesAndShareLinks() throws Exception {
        MvcResult reg = mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new RegisterRequest("Arjun Mehta", "arjun@fintrack.io", "Password123!", "INR"))))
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
        UUID catId = UUID.fromString(categories.get(0).get("id").asText());

        mockMvc.perform(post("/api/v1/transactions")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new TransactionRequest(
                    accountId, null, catId, TransactionType.EXPENSE,
                    new BigDecimal("4500.00"), "INR", PaymentMethod.UPI,
                    LocalDate.now(), "BigBasket", "Groceries", List.of("essentials")))))
            .andExpect(status().isCreated());

        // 1. PDF Export check (%PDF header)
        byte[] pdfBytes = mockMvc.perform(get("/api/v1/reports/monthly-statement/export?format=pdf")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(pdfBytes, 0, 4)).isEqualTo("%PDF");

        // 2. Excel Export check (3 sheets + formula)
        byte[] xlsxBytes = mockMvc.perform(get("/api/v1/reports/monthly-statement/export?format=xlsx")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsByteArray();
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(xlsxBytes))) {
            assertThat(wb.getNumberOfSheets()).isEqualTo(3);
            assertThat(wb.getSheetAt(0).getSheetName()).isEqualTo("Executive Summary");
        }

        // 3. CSV Export check
        byte[] csvBytes = mockMvc.perform(get("/api/v1/reports/monthly-statement/export?format=csv")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(csvBytes)).contains("Monthly Financial Statement");

        // 4. Async background export
        MvcResult asyncRes = mockMvc.perform(post("/api/v1/reports/monthly-statement/export-async?format=csv")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isAccepted())
            .andReturn();
        String jobId = objectMapper.readTree(asyncRes.getResponse().getContentAsString()).get("jobId").asText();
        Thread.sleep(300);
        mockMvc.perform(get("/api/v1/reports/exports/" + jobId)
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk());

        // 5. Email report to user
        mockMvc.perform(post("/api/v1/reports/monthly-statement/email")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("sent"));

        // 6. Templates CRUD + Export by Template UUID + Schedule CRUD & Run
        MvcResult tplRes = mockMvc.perform(post("/api/v1/reports/templates")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new ReportDtos.SaveTemplateRequest(
                    "Monthly Grocery Template", "Track essentials", "CUSTOM",
                    Map.of("tags", List.of("essentials"), "chartTypes", List.of("DONUT")), true))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.favorite").value(true))
            .andReturn();
        UUID tplId = UUID.fromString(objectMapper.readTree(tplRes.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(post("/api/v1/reports/templates/" + tplId + "/favorite")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.favorite").value(false));

        mockMvc.perform(get("/api/v1/reports/" + tplId + "/export?format=csv")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk());

        MvcResult schedRes = mockMvc.perform(post("/api/v1/reports/schedules")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new ReportDtos.CreateScheduleRequest(
                    tplId, "Weekly Essentials Digest", "CUSTOM", "WEEKLY", "pdf", "arjun@fintrack.io", LocalDate.now()))))
            .andExpect(status().isCreated())
            .andReturn();
        UUID schedId = UUID.fromString(objectMapper.readTree(schedRes.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(post("/api/v1/reports/schedules/" + schedId + "/run")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk());
        managementService.dispatchDueScheduledReports();

        // 7. Shareable read-only link (public unauthenticated GET)
        MvcResult shareRes = mockMvc.perform(post("/api/v1/reports/share?type=MONTHLY_STATEMENT&expiryHours=24")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isCreated())
            .andReturn();
        String shareToken = objectMapper.readTree(shareRes.getResponse().getContentAsString()).get("token").asText();

        mockMvc.perform(get("/api/v1/reports/shared/" + shareToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.metadata.reportType").value("MONTHLY_STATEMENT"));

        // Cleanup deletes
        mockMvc.perform(delete("/api/v1/reports/schedules/" + schedId).header("Authorization", "Bearer " + token))
            .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/reports/templates/" + tplId).header("Authorization", "Bearer " + token))
            .andExpect(status().isNoContent());
    }
}
