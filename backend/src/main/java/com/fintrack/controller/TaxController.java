package com.fintrack.controller;

import com.fintrack.dto.finance.Phase6Dtos;
import com.fintrack.security.SecurityUtils;
import com.fintrack.service.TaxService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/tax")
@RequiredArgsConstructor
@Tag(name = "Tax Helper (India)", description = "80C, 80D, HRA, 80CCD, 24(b) deduction tracking and tax report export")
public class TaxController {

    private final TaxService taxService;

    @GetMapping("/summary")
    @Operation(summary = "Get tax deduction totals against statutory limits")
    public ResponseEntity<Phase6Dtos.TaxSummaryResponse> summary(@RequestParam(required = false) Integer year) {
        int fy = year != null ? year : LocalDate.now().getYear();
        return ResponseEntity.ok(taxService.getSummary(SecurityUtils.currentUserId(), fy));
    }

    @GetMapping("/export")
    @Operation(summary = "Export tax-ready CSV report")
    public ResponseEntity<byte[]> export(@RequestParam(required = false) Integer year) {
        int fy = year != null ? year : LocalDate.now().getYear();
        byte[] data = taxService.exportTaxCsv(SecurityUtils.currentUserId(), fy);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"fintrack-tax-report-" + fy + ".csv\"")
            .contentType(MediaType.parseMediaType("text/csv"))
            .body(data);
    }
}
