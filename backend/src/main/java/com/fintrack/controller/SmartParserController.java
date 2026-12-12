package com.fintrack.controller;

import com.fintrack.dto.smart.SmartDtos;
import com.fintrack.security.SecurityUtils;
import com.fintrack.service.SmartParserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/smart")
@RequiredArgsConstructor
@Tag(name = "Smart Parsers & Merchant Learning", description = "Natural-language quick add, India UPI/bank SMS parser, and merchant-to-category learning")
public class SmartParserController {

    private final SmartParserService smartParserService;

    @PostMapping("/parse-text")
    @Operation(summary = "Parse natural language or voice transcript into a transaction draft")
    public ResponseEntity<SmartDtos.ParsedTransactionDraft> parseText(
        @Valid @RequestBody SmartDtos.ParseTextRequest request
    ) {
        return ResponseEntity.ok(smartParserService.parseNaturalLanguage(SecurityUtils.currentUserId(), request.text()));
    }

    @PostMapping("/parse-sms")
    @Operation(summary = "Parse Indian bank or UPI SMS text into a transaction draft")
    public ResponseEntity<SmartDtos.ParsedTransactionDraft> parseSms(
        @Valid @RequestBody SmartDtos.ParseTextRequest request
    ) {
        return ResponseEntity.ok(smartParserService.parseSms(SecurityUtils.currentUserId(), request.text()));
    }

    @GetMapping("/merchants")
    @Operation(summary = "List learned merchant-to-category mappings")
    public ResponseEntity<List<SmartDtos.MerchantMappingResponse>> listMerchants() {
        return ResponseEntity.ok(smartParserService.listLearnedMerchants(SecurityUtils.currentUserId()));
    }

    @PostMapping("/learn-merchant")
    @Operation(summary = "Teach or update a merchant-to-category mapping")
    public ResponseEntity<SmartDtos.MerchantMappingResponse> learnMerchant(
        @Valid @RequestBody SmartDtos.LearnMerchantRequest request
    ) {
        return ResponseEntity.ok(smartParserService.learnMerchantExplicit(SecurityUtils.currentUserId(), request));
    }
}
