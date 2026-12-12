package com.fintrack;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintrack.domain.enums.PaymentMethod;
import com.fintrack.domain.enums.TransactionType;
import com.fintrack.dto.auth.RegisterRequest;
import com.fintrack.dto.smart.SmartDtos;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SmartAndSafeToSpendIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;

    @BeforeEach
    void clean() {
        userRepository.deleteAll();
    }

    @Test
    void safeToSpendNlSmsParserAndMerchantLearningFlow() throws Exception {
        MvcResult regRes = mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new RegisterRequest("Rohan Verma", "rohan@fintrack.io", "Password123!", "INR"))))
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

        UUID salaryCatId = null;
        UUID transportCatId = null;
        UUID foodCatId = null;
        for (JsonNode c : categories) {
            if ("Salary".equals(c.get("name").asText())) salaryCatId = UUID.fromString(c.get("id").asText());
            if ("Transport".equals(c.get("name").asText())) transportCatId = UUID.fromString(c.get("id").asText());
            if ("Food & Dining".equals(c.get("name").asText())) foodCatId = UUID.fromString(c.get("id").asText());
        }

        // 1. Add income & expense for today -> Safe-to-Spend calculates daily allowance
        LocalDate today = LocalDate.now();
        mockMvc.perform(post("/api/v1/transactions")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new TransactionRequest(
                    accountId, null, salaryCatId, TransactionType.INCOME,
                    new BigDecimal("60000.00"), "INR", PaymentMethod.BANK_TRANSFER,
                    today.withDayOfMonth(1), "Employer", "Salary", List.of("salary")))))
            .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/transactions")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new TransactionRequest(
                    accountId, null, foodCatId, TransactionType.EXPENSE,
                    new BigDecimal("250.00"), "INR", PaymentMethod.UPI,
                    today, "Blue Tokai", "Coffee", List.of("coffee")))))
            .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/analytics/safe-to-spend")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.currency").value("INR"))
            .andExpect(jsonPath("$.spentToday").value(250.00))
            .andExpect(jsonPath("$.dailySafeToSpend").isNumber());

        // 2. Natural-language parsing
        mockMvc.perform(post("/api/v1/smart/parse-text")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new SmartDtos.ParseTextRequest("paid Rahul 500 for dinner yesterday"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.amount").value(500))
            .andExpect(jsonPath("$.person").value("Rahul"))
            .andExpect(jsonPath("$.categoryName").value("Food & Dining"));

        // 3. India UPI SMS parsing + Merchant learning persistence
        mockMvc.perform(post("/api/v1/smart/learn-merchant")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new SmartDtos.LearnMerchantRequest("Rapido Bikes", transportCatId))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.categoryName").value("Transport"));

        mockMvc.perform(post("/api/v1/smart/parse-sms")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new SmartDtos.ParseTextRequest(
                    "Rs.145.00 debited from A/c **4421 on 10-12-26 to VPA rapido@icici (Rapido Bikes) Ref 998877"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.amount").value(145.00))
            .andExpect(jsonPath("$.merchant").value("Rapido Bikes"))
            .andExpect(jsonPath("$.categoryName").value("Transport"));
    }
}
