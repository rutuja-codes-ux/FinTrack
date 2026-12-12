package com.fintrack.controller;

import com.fintrack.dto.budget.BudgetResponse;
import com.fintrack.dto.goal.GoalResponse;
import com.fintrack.dto.scenario.ScenarioDtos;
import com.fintrack.security.SecurityUtils;
import com.fintrack.service.ScenarioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/scenarios")
@RequiredArgsConstructor
@Tag(name = "Scenario Planner", description = "Real-data What-If simulations across budgets, goals, and loan prepayments")
public class ScenarioController {

    private final ScenarioService scenarioService;

    @PostMapping("/simulate")
    @Operation(summary = "Run an instant Scenario Planner projection from real user history")
    public ResponseEntity<ScenarioDtos.SimulationResult> simulate(
        @Valid @RequestBody ScenarioDtos.SimulateRequest request
    ) {
        return ResponseEntity.ok(scenarioService.simulate(SecurityUtils.currentUserId(), request));
    }

    @GetMapping
    @Operation(summary = "List saved scenarios for side-by-side comparison")
    public ResponseEntity<List<ScenarioDtos.SavedScenarioResponse>> list() {
        return ResponseEntity.ok(scenarioService.listSaved(SecurityUtils.currentUserId()));
    }

    @PostMapping
    @Operation(summary = "Save a named scenario for comparison")
    public ResponseEntity<ScenarioDtos.SavedScenarioResponse> save(
        @Valid @RequestBody ScenarioDtos.SaveScenarioRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(scenarioService.saveScenario(SecurityUtils.currentUserId(), request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a saved scenario")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        scenarioService.deleteScenario(SecurityUtils.currentUserId(), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/apply-budget")
    @Operation(summary = "Convert a saved scenario's reduced spend limit into an active monthly budget")
    public ResponseEntity<BudgetResponse> applyToBudget(@PathVariable UUID id) {
        return ResponseEntity.ok(scenarioService.applyToBudget(SecurityUtils.currentUserId(), id));
    }

    @PostMapping("/{id}/create-goal")
    @Operation(summary = "Create a real savings goal from a saved scenario's annual impact")
    public ResponseEntity<GoalResponse> createGoal(@PathVariable UUID id) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(scenarioService.createGoalFromScenario(SecurityUtils.currentUserId(), id));
    }
}
