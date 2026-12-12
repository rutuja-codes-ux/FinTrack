package com.fintrack;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintrack.domain.enums.PaymentMethod;
import com.fintrack.domain.enums.TransactionType;
import com.fintrack.dto.auth.RegisterRequest;
import com.fintrack.dto.finance.Phase5Dtos;
import com.fintrack.dto.goal.GoalRequest;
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
class Phase5WealthHealthPlannerIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;

    @BeforeEach
    void clean() {
        userRepository.deleteAll();
    }

    @Test
    void netWorthHealthScoreGoalAutoAllocateWhatIfAndDigest() throws Exception {
        MvcResult regRes = mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new RegisterRequest("Ananya Sharma", "ananya@fintrack.io", "Password123!", "INR"))))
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
        UUID foodCatId = null;
        for (JsonNode c : categories) {
            if ("Salary".equals(c.get("name").asText())) salaryCatId = UUID.fromString(c.get("id").asText());
            if ("Food & Dining".equals(c.get("name").asText())) foodCatId = UUID.fromString(c.get("id").asText());
        }

        // 1. Create Emergency Fund Goal with 10% auto-allocation
        MvcResult goalRes = mockMvc.perform(post("/api/v1/goals")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new GoalRequest(
                    "6-Month Emergency Fund", new BigDecimal("180000"), BigDecimal.ZERO, "INR",
                    LocalDate.now().plusMonths(12), "Safety", "#10B981", "shield", new BigDecimal("10.00"), true))))
            .andExpect(status().isCreated())
            .andReturn();
        UUID goalId = UUID.fromString(objectMapper.readTree(goalRes.getResponse().getContentAsString()).get("id").asText());

        // 2. Log income (100,000 -> auto-allocates 10,000 to Emergency Fund!) & food expense
        mockMvc.perform(post("/api/v1/transactions")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new TransactionRequest(
                    accountId, null, salaryCatId, TransactionType.INCOME,
                    new BigDecimal("100000.00"), "INR", PaymentMethod.BANK_TRANSFER,
                    LocalDate.now(), "Employer", "Salary", List.of("salary")))))
            .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/transactions")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new TransactionRequest(
                    accountId, null, foodCatId, TransactionType.EXPENSE,
                    new BigDecimal("15000.00"), "INR", PaymentMethod.UPI,
                    LocalDate.now(), "Dining", "Food", List.of("food")))))
            .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/goals").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].currentAmount").value(10000.00));

        // 3. What-If simulation cutting Food by 20%
        mockMvc.perform(post("/api/v1/goals/" + goalId + "/what-if")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new Phase5Dtos.WhatIfRequest(foodCatId, 20.0, new BigDecimal("2000")))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.monthlyBoost").value(5000.00));

        // 4. Add Asset & check Net Worth
        mockMvc.perform(post("/api/v1/wealth/assets")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new Phase5Dtos.AssetRequest(
                    "Nifty 50 Index", "INVESTMENT", new BigDecimal("250000"), "INR", "SIP corpus"))))
            .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/wealth/net-worth").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.netWorth").isNumber())
            .andExpect(jsonPath("$.timeline.length()").value(1));

        // 5. Health Score (0-100) & Digest Delivery
        mockMvc.perform(get("/api/v1/wealth/health-score").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.score").isNumber())
            .andExpect(jsonPath("$.factors.length()").value(5));

        mockMvc.perform(post("/api/v1/wealth/digest/deliver?period=weekly").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.period").value("weekly"));
    }
}
