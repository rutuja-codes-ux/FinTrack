package com.fintrack.controller;

import com.fintrack.domain.enums.PaymentMethod;
import com.fintrack.domain.enums.TransactionType;
import com.fintrack.dto.common.PageResponse;
import com.fintrack.dto.transaction.*;
import com.fintrack.security.SecurityUtils;
import com.fintrack.service.TransactionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/transactions")
@RequiredArgsConstructor
@Tag(name = "Transactions", description = "Income, expense, transfer CRUD, search, soft delete + undo, bulk actions, and receipts")
public class TransactionController {

    private final TransactionService transactionService;

    @GetMapping
    @Operation(summary = "Search, filter, sort, and paginate transactions")
    public ResponseEntity<PageResponse<TransactionResponse>> list(
        @RequestParam(required = false) String search,
        @RequestParam(required = false) TransactionType type,
        @RequestParam(required = false) UUID categoryId,
        @RequestParam(required = false) UUID accountId,
        @RequestParam(required = false) PaymentMethod paymentMethod,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
        @RequestParam(required = false) BigDecimal minAmount,
        @RequestParam(required = false) BigDecimal maxAmount,
        @RequestParam(defaultValue = "false") boolean includeDeleted,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size,
        @RequestParam(defaultValue = "transactionDate") String sortBy,
        @RequestParam(defaultValue = "DESC") Sort.Direction direction
    ) {
        String safeSort = switch (sortBy) {
            case "amount", "convertedAmount", "createdAt", "transactionDate" -> sortBy;
            default -> "transactionDate";
        };
        Sort sort = Sort.by(direction, safeSort).and(Sort.by(Sort.Direction.DESC, "createdAt"));
        var pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)), sort);
        TransactionFilter filter = new TransactionFilter(
            search, type, categoryId, accountId, paymentMethod,
            startDate, endDate, minAmount, maxAmount, includeDeleted
        );
        return ResponseEntity.ok(transactionService.list(SecurityUtils.currentUserId(), filter, pageable));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get transaction details by ID")
    public ResponseEntity<TransactionResponse> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(transactionService.getById(SecurityUtils.currentUserId(), id));
    }

    @PostMapping
    @Operation(summary = "Create a new transaction and update account balance")
    public ResponseEntity<TransactionResponse> create(@Valid @RequestBody TransactionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(transactionService.create(SecurityUtils.currentUserId(), request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update an existing transaction and adjust account balance")
    public ResponseEntity<TransactionResponse> update(
        @PathVariable UUID id,
        @Valid @RequestBody TransactionRequest request
    ) {
        return ResponseEntity.ok(transactionService.update(SecurityUtils.currentUserId(), id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Soft-delete a transaction and reverse its balance impact")
    public ResponseEntity<Void> softDelete(@PathVariable UUID id) {
        transactionService.softDelete(SecurityUtils.currentUserId(), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/restore")
    @Operation(summary = "Restore a soft-deleted transaction (undo)")
    public ResponseEntity<TransactionResponse> restore(@PathVariable UUID id) {
        return ResponseEntity.ok(transactionService.restore(SecurityUtils.currentUserId(), id));
    }

    @PostMapping("/bulk")
    @Operation(summary = "Perform bulk delete, restore, or category update on transactions")
    public ResponseEntity<Map<String, Integer>> bulkAction(@Valid @RequestBody BulkTransactionRequest request) {
        return ResponseEntity.ok(transactionService.bulkAction(SecurityUtils.currentUserId(), request));
    }

    @PostMapping(value = "/{id}/receipt", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload optional receipt image or PDF for a transaction")
    public ResponseEntity<TransactionResponse> uploadReceipt(
        @PathVariable UUID id,
        @RequestParam("file") MultipartFile file
    ) {
        return ResponseEntity.ok(transactionService.uploadReceipt(SecurityUtils.currentUserId(), id, file));
    }

    @GetMapping("/{id}/receipt")
    @Operation(summary = "Download receipt file for a transaction")
    public ResponseEntity<Resource> downloadReceipt(@PathVariable UUID id) {
        Resource resource = transactionService.loadReceipt(SecurityUtils.currentUserId(), id);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + resource.getFilename() + "\"")
            .body(resource);
    }
}
