package com.fintrack;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintrack.domain.enums.PaymentMethod;
import com.fintrack.domain.enums.RecurrenceFrequency;
import com.fintrack.domain.enums.TransactionType;
import com.fintrack.dto.auth.RegisterRequest;
import com.fintrack.dto.finance.Phase4Dtos;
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
class Phase4BillsCardsLoansIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;

    @BeforeEach
    void clean() {
        userRepository.deleteAll();
    }

    @Test
    void billsCalendarSubscriptionDetectorCardsAndLoanSimulator() throws Exception {
        MvcResult regRes = mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new RegisterRequest("Kavya Rao", "kavya@fintrack.io", "Password123!", "INR"))))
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
        UUID subsCatId = null;
        for (JsonNode c : categories) {
            if ("Subscriptions".equals(c.get("name").asText())) subsCatId = UUID.fromString(c.get("id").asText());
        }

        // 1. Bill creation, reminder trigger, and markPaid
        MvcResult billRes = mockMvc.perform(post("/api/v1/bills")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new Phase4Dtos.BillRequest(
                    accountId, subsCatId, "Electricity Bill", new BigDecimal("2200.00"), "INR",
                    RecurrenceFrequency.MONTHLY, LocalDate.now().plusDays(1), "BESCOM"))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.dueStatus").value("DUE_SOON"))
            .andReturn();
        UUID billId = UUID.fromString(objectMapper.readTree(billRes.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(post("/api/v1/bills/send-reminders").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.sent").value(1));

        mockMvc.perform(post("/api/v1/bills/" + billId + "/mark-paid").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk());

        // 2. Subscription detector flags price hike from transaction history
        LocalDate today = LocalDate.now();
        mockMvc.perform(post("/api/v1/transactions")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new TransactionRequest(
                    accountId, null, subsCatId, TransactionType.EXPENSE,
                    new BigDecimal("499.00"), "INR", PaymentMethod.CARD,
                    today.minusDays(30), "Netflix India", "Plan", List.of("sub")))))
            .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/transactions")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new TransactionRequest(
                    accountId, null, subsCatId, TransactionType.EXPENSE,
                    new BigDecimal("649.00"), "INR", PaymentMethod.CARD,
                    today, "Netflix India", "Plan hike", List.of("sub")))))
            .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/subscriptions/detect").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items[?(@.merchant=='Netflix India')].priceHiked").value(true));

        // 3. Credit Card + Payment
        MvcResult cardRes = mockMvc.perform(post("/api/v1/cards-loans/cards")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new Phase4Dtos.CreditCardRequest(
                    "HDFC Millennia", "4321", new BigDecimal("100000"), new BigDecimal("25000"),
                    new BigDecimal("25000"), new BigDecimal("1250"), 1, today.getDayOfMonth(), "INR", "#6366F1", null))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.utilizationPercent").value(25.0))
            .andExpect(jsonPath("$.minDueAlert").value(true))
            .andReturn();
        UUID cardId = UUID.fromString(objectMapper.readTree(cardRes.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(post("/api/v1/cards-loans/cards/" + cardId + "/pay")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new Phase4Dtos.CardPaymentRequest(new BigDecimal("5000"), accountId))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.currentBalance").value(20000.0));

        // 4. Loan + Prepayment Simulator
        MvcResult loanRes = mockMvc.perform(post("/api/v1/cards-loans/loans")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new Phase4Dtos.LoanRequest(
                    "Car Loan", "SBI", new BigDecimal("500000"), new BigDecimal("500000"),
                    new BigDecimal("9.0"), 60, null, today, today.plusMonths(1), "INR"))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.emiAmount").isNumber())
            .andReturn();
        UUID loanId = UUID.fromString(objectMapper.readTree(loanRes.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(post("/api/v1/cards-loans/loans/" + loanId + "/simulate-prepayment?extraMonthly=5000")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.interestSaved").isNumber())
            .andExpect(jsonPath("$.monthsSaved").isNumber());
    }
}
