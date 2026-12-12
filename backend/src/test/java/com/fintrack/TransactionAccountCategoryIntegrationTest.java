package com.fintrack;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintrack.domain.enums.AccountType;
import com.fintrack.domain.enums.CategoryType;
import com.fintrack.domain.enums.PaymentMethod;
import com.fintrack.domain.enums.TransactionType;
import com.fintrack.dto.account.AccountRequest;
import com.fintrack.dto.account.TransferRequest;
import com.fintrack.dto.auth.RegisterRequest;
import com.fintrack.dto.category.CategoryRequest;
import com.fintrack.dto.transaction.BulkTransactionRequest;
import com.fintrack.dto.transaction.TransactionRequest;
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
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TransactionAccountCategoryIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;

    @BeforeEach
    void clean() {
        userRepository.deleteAll();
    }

    private String registerAndGetToken(String email, String currency) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new RegisterRequest("Test User", email, "Password123!", currency))))
            .andExpect(status().isCreated())
            .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
    }

    @Test
    void fullAccountCategoryTransactionAndIsolationFlow() throws Exception {
        String tokenA = registerAndGetToken("usera@fintrack.io", "USD");
        String tokenB = registerAndGetToken("userb@fintrack.io", "USD");

        // Create two accounts for User A
        MvcResult acc1Res = mockMvc.perform(post("/api/v1/accounts")
                .header("Authorization", "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new AccountRequest("Checking", AccountType.BANK, new BigDecimal("1000.00"), "USD", "#6366F1", "landmark", true))))
            .andExpect(status().isCreated())
            .andReturn();
        UUID checkingId = UUID.fromString(objectMapper.readTree(acc1Res.getResponse().getContentAsString()).get("id").asText());

        MvcResult acc2Res = mockMvc.perform(post("/api/v1/accounts")
                .header("Authorization", "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new AccountRequest("UPI Wallet", AccountType.UPI, new BigDecimal("200.00"), "USD", "#10B981", "smartphone", false))))
            .andExpect(status().isCreated())
            .andReturn();
        UUID upiId = UUID.fromString(objectMapper.readTree(acc2Res.getResponse().getContentAsString()).get("id").asText());

        // Transfer 250 from Checking to UPI Wallet
        mockMvc.perform(post("/api/v1/accounts/transfer")
                .header("Authorization", "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new TransferRequest(checkingId, upiId, new BigDecimal("250.00"), LocalDate.now(), "Top up"))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.type").value("TRANSFER"));

        // Create custom category
        MvcResult catRes = mockMvc.perform(post("/api/v1/categories")
                .header("Authorization", "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new CategoryRequest("Coffee Shops", CategoryType.EXPENSE, "coffee", "#B45309"))))
            .andExpect(status().isCreated())
            .andReturn();
        UUID coffeeCatId = UUID.fromString(objectMapper.readTree(catRes.getResponse().getContentAsString()).get("id").asText());

        // Create expense on Checking (750 - 50 = 700)
        MvcResult txRes = mockMvc.perform(post("/api/v1/transactions")
                .header("Authorization", "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new TransactionRequest(
                    checkingId, null, coffeeCatId, TransactionType.EXPENSE,
                    new BigDecimal("50.00"), "USD", PaymentMethod.CARD,
                    LocalDate.now(), "Blue Bottle", "Morning espresso", List.of("coffee", "work")
                ))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.merchant").value("Blue Bottle"))
            .andReturn();
        UUID txId = UUID.fromString(objectMapper.readTree(txRes.getResponse().getContentAsString()).get("id").asText());

        // Verify Checking balance is now 700.00
        mockMvc.perform(get("/api/v1/accounts")
                .header("Authorization", "Bearer " + tokenA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accounts[?(@.name=='Checking')].balance").value(700.00));

        // User B isolation check -> 404 on User A's transaction
        mockMvc.perform(get("/api/v1/transactions/" + txId)
                .header("Authorization", "Bearer " + tokenB))
            .andExpect(status().isNotFound());

        // Soft delete + undo restore
        mockMvc.perform(delete("/api/v1/transactions/" + txId)
                .header("Authorization", "Bearer " + tokenA))
            .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/accounts")
                .header("Authorization", "Bearer " + tokenA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accounts[?(@.name=='Checking')].balance").value(750.00));

        mockMvc.perform(post("/api/v1/transactions/" + txId + "/restore")
                .header("Authorization", "Bearer " + tokenA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.deleted").value(false));

        // Search & filter
        mockMvc.perform(get("/api/v1/transactions?search=espresso&type=EXPENSE")
                .header("Authorization", "Bearer " + tokenA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(1));

        // Upload & download receipt
        MockMultipartFile receipt = new MockMultipartFile("file", "receipt.png", "image/png", "PNGDATA".getBytes());
        mockMvc.perform(multipart("/api/v1/transactions/" + txId + "/receipt")
                .file(receipt)
                .header("Authorization", "Bearer " + tokenA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.receiptUrl").value("/api/v1/transactions/" + txId + "/receipt"));

        mockMvc.perform(get("/api/v1/transactions/" + txId + "/receipt")
                .header("Authorization", "Bearer " + tokenA))
            .andExpect(status().isOk());

        // Bulk delete
        mockMvc.perform(post("/api/v1/transactions/bulk")
                .header("Authorization", "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new BulkTransactionRequest(List.of(txId), BulkTransactionRequest.BulkAction.DELETE, null))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.affected").value(1));
    }
}
