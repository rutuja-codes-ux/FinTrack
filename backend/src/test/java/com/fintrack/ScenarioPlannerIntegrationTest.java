package com.fintrack;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintrack.domain.entity.Goal;
import com.fintrack.domain.entity.User;
import com.fintrack.dto.auth.RegisterRequest;
import com.fintrack.dto.scenario.ScenarioDtos;
import com.fintrack.repository.UserRepository;
import com.fintrack.service.ScenarioService;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ScenarioPlannerIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;

    @BeforeEach
    void clean() {
        userRepository.deleteAll();
    }

    @Test
    void unitEdgeCasesZeroNegativeHugeAndAlreadyMetGoalEta() {
        Goal g = Goal.builder().name("Reserve").targetAmount(new BigDecimal("100000"))
            .currentAmount(new BigDecimal("100000")).build();
        ScenarioService.EtaComparison alreadyMet = ScenarioService.computeGoalEta(g, BigDecimal.ZERO, new BigDecimal("5000"));
        assertThat(alreadyMet.beforeMonths()).isZero();
        assertThat(alreadyMet.afterMonths()).isZero();
        assertThat(alreadyMet.monthsSaved()).isZero();

        Goal active = Goal.builder().name("Home Down Payment").targetAmount(new BigDecimal("120000"))
            .currentAmount(new BigDecimal("20000")).build();
        // Zero and negative monthly savings do not divide by zero
        ScenarioService.EtaComparison negativeBase = ScenarioService.computeGoalEta(
            active, new BigDecimal("-4000"), new BigDecimal("5000"));
        assertThat(negativeBase.beforeMonths()).isEqualTo(120);
        assertThat(negativeBase.afterMonths()).isEqualTo(20);
        assertThat(negativeBase.monthsSaved()).isEqualTo(100);

        // Huge target safeguards integer overflow with 600-month cap
        Goal huge = Goal.builder().name("Estate").targetAmount(new BigDecimal("999999999999999"))
            .currentAmount(BigDecimal.ZERO).build();
        ScenarioService.EtaComparison capped = ScenarioService.computeGoalEta(huge, BigDecimal.ONE, new BigDecimal("10"));
        assertThat(capped.beforeMonths()).isEqualTo(600);
        assertThat(capped.afterMonths()).isEqualTo(600);
    }

    @Test
    void freshUserReceivesInsufficientHistoryEmptyStateAndAuthenticatedUserCanSimulateSaveAndAct() throws Exception {
        // 1. Fresh user with zero history gets insufficientData = true instead of fake numbers
        MvcResult reg = mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new RegisterRequest("Aarav Mehta", "fresh.scenario@fintrack.io", "SecurePass123!", "INR"))))
            .andExpect(status().isCreated())
            .andReturn();
        String freshToken = objectMapper.readTree(reg.getResponse().getContentAsString()).get("accessToken").asText();

        mockMvc.perform(post("/api/v1/scenarios/simulate")
                .header("Authorization", "Bearer " + freshToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new ScenarioDtos.SimulateRequest("BUDGET_CUT", null, null, null,
                        new BigDecimal("20"), BigDecimal.ZERO, BigDecimal.ZERO, null))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.insufficientData").value(true))
            .andExpect(jsonPath("$.isProjection").value(true))
            .andExpect(jsonPath("$.missingDataMessage").exists());

        // 2. User with 3-month guest/realistic ledger gets real calculations across all modes
        MvcResult guest = mockMvc.perform(post("/api/v1/auth/guest?currency=INR"))
            .andExpect(status().isCreated())
            .andReturn();
        String guestToken = objectMapper.readTree(guest.getResponse().getContentAsString()).get("accessToken").asText();

        // Find overall budget cut 20%
        mockMvc.perform(post("/api/v1/scenarios/simulate")
                .header("Authorization", "Bearer " + guestToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new ScenarioDtos.SimulateRequest("BUDGET_CUT", null, null, null,
                        new BigDecimal("20"), BigDecimal.ZERO, BigDecimal.ZERO, null))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.insufficientData").value(false))
            .andExpect(jsonPath("$.isProjection").value(true))
            .andExpect(jsonPath("$.assumptions").value(org.hamcrest.Matchers.containsString("Projection")))
            .andExpect(jsonPath("$.monthlyImpact").value(org.hamcrest.Matchers.greaterThan(0.0)));

        // Income boost simulation
        mockMvc.perform(post("/api/v1/scenarios/simulate")
                .header("Authorization", "Bearer " + guestToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new ScenarioDtos.SimulateRequest("INCOME_BOOST", null, null, null,
                        BigDecimal.ZERO, new BigDecimal("10000"), BigDecimal.ZERO, null))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.monthlyImpact").value(10000));

        // Loan prepayment empty-state before adding a loan
        mockMvc.perform(post("/api/v1/scenarios/simulate")
                .header("Authorization", "Bearer " + guestToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new ScenarioDtos.SimulateRequest("LOAN_PREPAY", null, null, null,
                        BigDecimal.ZERO, new BigDecimal("5000"), BigDecimal.ZERO, null))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.scenarioType").value("LOAN_PREPAY"))
            .andExpect(jsonPath("$.insufficientData").value(true));

        // Create a real Loan and re-run LOAN_PREPAY simulation
        mockMvc.perform(post("/api/v1/cards-loans/loans")
                .header("Authorization", "Bearer " + guestToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"name":"Home Loan","principalAmount":500000,"annualInterestRate":8.5,"tenureMonths":60,"currency":"INR"}
                    """))
            .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/scenarios/simulate")
                .header("Authorization", "Bearer " + guestToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new ScenarioDtos.SimulateRequest("LOAN_PREPAY", null, null, null,
                        BigDecimal.ZERO, new BigDecimal("5000"), BigDecimal.ZERO, null))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.scenarioType").value("LOAN_PREPAY"))
            .andExpect(jsonPath("$.insufficientData").value(false))
            .andExpect(jsonPath("$.totalInterestSaved").value(org.hamcrest.Matchers.greaterThan(0.0)));

        // Save a scenario, list, convert to Goal, apply Budget, and delete
        ScenarioDtos.SaveScenarioRequest saveReq = new ScenarioDtos.SaveScenarioRequest(
            "Trim Spending 15%",
            new ScenarioDtos.SimulateRequest("BUDGET_CUT", null, null, null,
                new BigDecimal("15"), BigDecimal.ZERO, BigDecimal.ZERO, null)
        );
        MvcResult savedRes = mockMvc.perform(post("/api/v1/scenarios")
                .header("Authorization", "Bearer " + guestToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(saveReq)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.name").value("Trim Spending 15%"))
            .andReturn();
        String savedId = objectMapper.readTree(savedRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(get("/api/v1/scenarios")
                .header("Authorization", "Bearer " + guestToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(post("/api/v1/scenarios/" + savedId + "/apply-budget")
                .header("Authorization", "Bearer " + guestToken))
            .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/scenarios/" + savedId + "/create-goal")
                .header("Authorization", "Bearer " + guestToken))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.name").value("Trim Spending 15% Savings Target"));

        mockMvc.perform(delete("/api/v1/scenarios/" + savedId)
                .header("Authorization", "Bearer " + guestToken))
            .andExpect(status().isNoContent());

        // User table sanity check
        assertThat(userRepository.count()).isEqualTo(2);
    }
}
