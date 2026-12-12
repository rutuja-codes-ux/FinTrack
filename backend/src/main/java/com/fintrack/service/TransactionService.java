package com.fintrack.service;

import com.fintrack.domain.entity.Account;
import com.fintrack.domain.entity.Category;
import com.fintrack.domain.entity.Transaction;
import com.fintrack.domain.entity.User;
import com.fintrack.domain.enums.TransactionType;
import com.fintrack.dto.common.PageResponse;
import com.fintrack.dto.transaction.*;
import com.fintrack.event.TransactionChangedEvent;
import com.fintrack.exception.BadRequestException;
import com.fintrack.exception.ResourceNotFoundException;
import com.fintrack.mapper.TransactionMapper;
import com.fintrack.repository.AccountRepository;
import com.fintrack.repository.TransactionRepository;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.*;

/**
 * Core transaction service managing CRUD, search/filtering, soft delete + undo, bulk actions, and receipts.
 */
@Service
@RequiredArgsConstructor
public class TransactionService {

    private static final Set<String> ALLOWED_RECEIPT_TYPES = Set.of(
        "image/png", "image/jpeg", "image/webp", "application/pdf"
    );

    private final TransactionRepository transactionRepository;
    private final AccountRepository accountRepository;
    private final AccountService accountService;
    private final CategoryService categoryService;
    private final UserService userService;
    private final CurrencyService currencyService;
    private final TransactionMapper transactionMapper;
    private final ApplicationEventPublisher eventPublisher;
    private final SmartParserService smartParserService;
    private final GoalService goalService;

    @Value("${app.upload.receipts-dir:./uploads/receipts}")
    private String receiptsDir;

    @Transactional(readOnly = true)
    public PageResponse<TransactionResponse> list(UUID userId, TransactionFilter filter, Pageable pageable) {
        Specification<Transaction> spec = buildSpec(userId, filter);
        Page<TransactionResponse> page = transactionRepository.findAll(spec, pageable)
            .map(transactionMapper::toResponse);
        return PageResponse.from(page);
    }

    @Transactional(readOnly = true)
    public TransactionResponse getById(UUID userId, UUID id) {
        return transactionMapper.toResponse(getOwnedOrThrow(userId, id));
    }

    @Transactional
    public TransactionResponse create(UUID userId, TransactionRequest request) {
        User user = userService.getUserOrThrow(userId);
        Account account = accountService.getOwnedAccountOrThrow(userId, request.accountId());

        Account destination = null;
        if (request.type() == TransactionType.TRANSFER) {
            if (request.destinationAccountId() == null) {
                throw new BadRequestException("Destination account is required for transfers");
            }
            if (request.destinationAccountId().equals(request.accountId())) {
                throw new BadRequestException("Source and destination accounts must be different");
            }
            destination = accountService.getOwnedAccountOrThrow(userId, request.destinationAccountId());
        }

        Category category = resolveCategory(userId, request.type(), request.categoryId());
        String txCurrency = request.currency() != null ? request.currency().toUpperCase() : account.getCurrency();
        BigDecimal convertedDefault = currencyService.convert(request.amount(), txCurrency, user.getDefaultCurrency());

        Transaction tx = Transaction.builder()
            .user(user)
            .account(account)
            .destinationAccount(destination)
            .category(category)
            .type(request.type())
            .amount(request.amount())
            .currency(txCurrency)
            .convertedAmount(convertedDefault)
            .paymentMethod(request.paymentMethod())
            .transactionDate(request.transactionDate())
            .merchant(trimOrNull(request.merchant()))
            .notes(trimOrNull(request.notes()))
            .tags(joinTags(request.tags()))
            .taxTag(trimOrNull(request.taxTag()))
            .encrypted(Boolean.TRUE.equals(request.encrypted()))
            .encryptedNote(trimOrNull(request.encryptedNote()))
            .build();

        applyBalanceEffect(tx, false);
        Transaction saved = transactionRepository.save(tx);
        if (category != null && saved.getMerchant() != null) {
            smartParserService.learnMerchantCategory(userId, saved.getMerchant(), category);
        }
        if (saved.getType() == TransactionType.INCOME) {
            goalService.autoAllocateFromIncome(userId, saved.getAmount(), saved.getCurrency());
        }
        eventPublisher.publishEvent(new TransactionChangedEvent(userId, saved.getTransactionDate()));
        return transactionMapper.toResponse(saved);
    }

    @Transactional
    public TransactionResponse update(UUID userId, UUID id, TransactionRequest request) {
        User user = userService.getUserOrThrow(userId);
        Transaction tx = getOwnedOrThrow(userId, id);
        if (tx.isDeleted()) {
            throw new BadRequestException("Restore a deleted transaction before editing it");
        }

        // Reverse previous balance effect before mutating
        applyBalanceEffect(tx, true);

        Account newAccount = accountService.getOwnedAccountOrThrow(userId, request.accountId());
        Account destination = null;
        if (request.type() == TransactionType.TRANSFER) {
            if (request.destinationAccountId() == null) {
                throw new BadRequestException("Destination account is required for transfers");
            }
            if (request.destinationAccountId().equals(request.accountId())) {
                throw new BadRequestException("Source and destination accounts must be different");
            }
            destination = accountService.getOwnedAccountOrThrow(userId, request.destinationAccountId());
        }

        Category category = resolveCategory(userId, request.type(), request.categoryId());
        String txCurrency = request.currency() != null ? request.currency().toUpperCase() : newAccount.getCurrency();
        BigDecimal convertedDefault = currencyService.convert(request.amount(), txCurrency, user.getDefaultCurrency());

        tx.setAccount(newAccount);
        tx.setDestinationAccount(destination);
        tx.setCategory(category);
        tx.setType(request.type());
        tx.setAmount(request.amount());
        tx.setCurrency(txCurrency);
        tx.setConvertedAmount(convertedDefault);
        tx.setPaymentMethod(request.paymentMethod());
        tx.setTransactionDate(request.transactionDate());
        tx.setMerchant(trimOrNull(request.merchant()));
        tx.setNotes(trimOrNull(request.notes()));
        tx.setTags(joinTags(request.tags()));
        tx.setTaxTag(trimOrNull(request.taxTag()));
        if (request.encrypted() != null) {
            tx.setEncrypted(request.encrypted());
        }
        tx.setEncryptedNote(trimOrNull(request.encryptedNote()));

        applyBalanceEffect(tx, false);
        Transaction saved = transactionRepository.save(tx);
        if (category != null && saved.getMerchant() != null) {
            smartParserService.learnMerchantCategory(userId, saved.getMerchant(), category);
        }
        if (saved.getType() == TransactionType.INCOME) {
            goalService.autoAllocateFromIncome(userId, saved.getAmount(), saved.getCurrency());
        }
        eventPublisher.publishEvent(new TransactionChangedEvent(userId, saved.getTransactionDate()));
        return transactionMapper.toResponse(saved);
    }

    @Transactional
    public void softDelete(UUID userId, UUID id) {
        Transaction tx = getOwnedOrThrow(userId, id);
        if (tx.isDeleted()) {
            return;
        }
        applyBalanceEffect(tx, true);
        tx.setDeleted(true);
        tx.setDeletedAt(Instant.now());
        transactionRepository.save(tx);
        eventPublisher.publishEvent(new TransactionChangedEvent(userId, tx.getTransactionDate()));
    }

    @Transactional
    public TransactionResponse restore(UUID userId, UUID id) {
        Transaction tx = getOwnedOrThrow(userId, id);
        if (!tx.isDeleted()) {
            return transactionMapper.toResponse(tx);
        }
        tx.setDeleted(false);
        tx.setDeletedAt(null);
        applyBalanceEffect(tx, false);
        Transaction saved = transactionRepository.save(tx);
        eventPublisher.publishEvent(new TransactionChangedEvent(userId, saved.getTransactionDate()));
        return transactionMapper.toResponse(saved);
    }

    @Transactional
    public Map<String, Integer> bulkAction(UUID userId, BulkTransactionRequest request) {
        List<Transaction> transactions = transactionRepository.findByIdInAndUserId(request.transactionIds(), userId);
        int affected = 0;

        Category newCategory = null;
        if (request.action() == BulkTransactionRequest.BulkAction.UPDATE_CATEGORY) {
            if (request.categoryId() == null) {
                throw new BadRequestException("categoryId is required for UPDATE_CATEGORY");
            }
            newCategory = categoryService.getOwnedCategoryOrThrow(userId, request.categoryId());
        }

        for (Transaction tx : transactions) {
            switch (request.action()) {
                case DELETE -> {
                    if (!tx.isDeleted()) {
                        applyBalanceEffect(tx, true);
                        tx.setDeleted(true);
                        tx.setDeletedAt(Instant.now());
                        affected++;
                    }
                }
                case RESTORE -> {
                    if (tx.isDeleted()) {
                        tx.setDeleted(false);
                        tx.setDeletedAt(null);
                        applyBalanceEffect(tx, false);
                        affected++;
                    }
                }
                case UPDATE_CATEGORY -> {
                    if (tx.getType() != TransactionType.TRANSFER) {
                        tx.setCategory(newCategory);
                        affected++;
                    }
                }
            }
        }
        transactionRepository.saveAll(transactions);
        return Map.of("affected", affected);
    }

    @Transactional
    public TransactionResponse uploadReceipt(UUID userId, UUID id, MultipartFile file) {
        Transaction tx = getOwnedOrThrow(userId, id);
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Receipt file is empty");
        }
        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_RECEIPT_TYPES.contains(contentType.toLowerCase())) {
            throw new BadRequestException("Unsupported file type. Allowed: PNG, JPEG, WEBP, PDF");
        }

        String ext = switch (contentType.toLowerCase()) {
            case "image/png" -> ".png";
            case "image/jpeg" -> ".jpg";
            case "image/webp" -> ".webp";
            default -> ".pdf";
        };

        try {
            Path userDir = Paths.get(receiptsDir, userId.toString()).toAbsolutePath().normalize();
            Files.createDirectories(userDir);
            String filename = id + "_" + UUID.randomUUID() + ext;
            Path target = userDir.resolve(filename).normalize();
            Files.copy(file.getInputStream(), target, StandardCopyOption.REPLACE_EXISTING);

            tx.setReceiptUrl("/api/v1/transactions/" + id + "/receipt");
            transactionRepository.save(tx);
            return transactionMapper.toResponse(tx);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to store receipt file", ex);
        }
    }

    @Transactional(readOnly = true)
    public Resource loadReceipt(UUID userId, UUID id) {
        Transaction tx = getOwnedOrThrow(userId, id);
        if (tx.getReceiptUrl() == null) {
            throw new ResourceNotFoundException("Receipt not found for this transaction");
        }
        try {
            Path userDir = Paths.get(receiptsDir, userId.toString()).toAbsolutePath().normalize();
            if (!Files.exists(userDir)) {
                throw new ResourceNotFoundException("Receipt file not found");
            }
            try (var stream = Files.list(userDir)) {
                Path match = stream
                    .filter(p -> p.getFileName().toString().startsWith(id + "_"))
                    .findFirst()
                    .orElseThrow(() -> new ResourceNotFoundException("Receipt file not found"));
                return new UrlResource(match.toUri());
            }
        } catch (IOException ex) {
            throw new ResourceNotFoundException("Receipt file not accessible");
        }
    }

    private Category resolveCategory(UUID userId, TransactionType type, UUID categoryId) {
        if (type == TransactionType.TRANSFER) {
            return null;
        }
        if (categoryId == null) {
            throw new BadRequestException("Category is required for expense and income transactions");
        }
        return categoryService.getOwnedCategoryOrThrow(userId, categoryId);
    }

    private void applyBalanceEffect(Transaction tx, boolean reverse) {
        Account source = tx.getAccount();
        BigDecimal deltaInSourceCurrency = currencyService.convert(tx.getAmount(), tx.getCurrency(), source.getCurrency());
        int sign = reverse ? -1 : 1;

        switch (tx.getType()) {
            case EXPENSE -> source.setBalance(source.getBalance().subtract(deltaInSourceCurrency.multiply(BigDecimal.valueOf(sign))));
            case INCOME -> source.setBalance(source.getBalance().add(deltaInSourceCurrency.multiply(BigDecimal.valueOf(sign))));
            case TRANSFER -> {
                source.setBalance(source.getBalance().subtract(deltaInSourceCurrency.multiply(BigDecimal.valueOf(sign))));
                if (tx.getDestinationAccount() != null) {
                    Account dest = tx.getDestinationAccount();
                    BigDecimal deltaInDest = currencyService.convert(tx.getAmount(), tx.getCurrency(), dest.getCurrency());
                    dest.setBalance(dest.getBalance().add(deltaInDest.multiply(BigDecimal.valueOf(sign))));
                    accountRepository.save(dest);
                }
            }
        }
        accountRepository.save(source);
    }

    private Specification<Transaction> buildSpec(UUID userId, TransactionFilter filter) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("user").get("id"), userId));

            if (filter == null || !filter.includeDeleted()) {
                predicates.add(cb.isFalse(root.get("deleted")));
            }
            if (filter != null) {
                if (filter.type() != null) {
                    predicates.add(cb.equal(root.get("type"), filter.type()));
                }
                if (filter.categoryId() != null) {
                    predicates.add(cb.equal(root.get("category").get("id"), filter.categoryId()));
                }
                if (filter.accountId() != null) {
                    predicates.add(cb.or(
                        cb.equal(root.get("account").get("id"), filter.accountId()),
                        cb.equal(root.get("destinationAccount").get("id"), filter.accountId())
                    ));
                }
                if (filter.paymentMethod() != null) {
                    predicates.add(cb.equal(root.get("paymentMethod"), filter.paymentMethod()));
                }
                if (filter.startDate() != null) {
                    predicates.add(cb.greaterThanOrEqualTo(root.get("transactionDate"), filter.startDate()));
                }
                if (filter.endDate() != null) {
                    predicates.add(cb.lessThanOrEqualTo(root.get("transactionDate"), filter.endDate()));
                }
                if (filter.minAmount() != null) {
                    predicates.add(cb.greaterThanOrEqualTo(root.get("convertedAmount"), filter.minAmount()));
                }
                if (filter.maxAmount() != null) {
                    predicates.add(cb.lessThanOrEqualTo(root.get("convertedAmount"), filter.maxAmount()));
                }
                if (filter.search() != null && !filter.search().isBlank()) {
                    String pattern = "%" + filter.search().trim().toLowerCase() + "%";
                    var categoryJoin = root.join("category", JoinType.LEFT);
                    predicates.add(cb.or(
                        cb.like(cb.lower(cb.coalesce(root.get("merchant"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("notes"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("tags"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(categoryJoin.get("name"), "")), pattern)
                    ));
                }
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private Transaction getOwnedOrThrow(UUID userId, UUID id) {
        return transactionRepository.findByIdAndUserId(id, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Transaction not found"));
    }

    private String trimOrNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private String joinTags(List<String> tags) {
        if (tags == null || tags.isEmpty()) {
            return null;
        }
        return tags.stream()
            .filter(Objects::nonNull)
            .map(String::trim)
            .filter(s -> !s.isEmpty())
            .distinct()
            .collect(java.util.stream.Collectors.joining(","));
    }
}
