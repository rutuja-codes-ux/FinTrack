package com.fintrack.controller;

import com.fintrack.dto.finance.Phase4Dtos;
import com.fintrack.security.SecurityUtils;
import com.fintrack.service.BillAndSubscriptionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/bills")
@RequiredArgsConstructor
@Tag(name = "Bills & Calendar", description = "Bill due-date calendar, 3d/1d reminders, and mark-as-paid automation")
public class BillController {

    private final BillAndSubscriptionService billService;

    @GetMapping
    @Operation(summary = "List upcoming, due-soon, and overdue bills")
    public ResponseEntity<List<Phase4Dtos.BillResponse>> list() {
        return ResponseEntity.ok(billService.listBills(SecurityUtils.currentUserId()));
    }

    @PostMapping
    @Operation(summary = "Add a recurring bill (rent, electricity, insurance, EMI, credit card)")
    public ResponseEntity<Phase4Dtos.BillResponse> create(@Valid @RequestBody Phase4Dtos.BillRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(billService.createBill(SecurityUtils.currentUserId(), req));
    }

    @PostMapping("/{id}/mark-paid")
    @Operation(summary = "Mark a bill as paid, create expense transaction, and advance next due date")
    public ResponseEntity<Phase4Dtos.BillResponse> markPaid(@PathVariable UUID id) {
        return ResponseEntity.ok(billService.markPaid(SecurityUtils.currentUserId(), id));
    }

    @PostMapping("/send-reminders")
    @Operation(summary = "Trigger 3-day / 1-day due reminders for authenticated user")
    public ResponseEntity<Map<String, Integer>> sendReminders() {
        return ResponseEntity.ok(Map.of("sent", billService.sendDueRemindersForUser(SecurityUtils.currentUserId())));
    }
}
