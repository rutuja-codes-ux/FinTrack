package com.fintrack.service;

import com.fintrack.domain.entity.Account;
import com.fintrack.domain.entity.Transaction;
import com.fintrack.domain.entity.User;
import com.fintrack.domain.enums.PaymentMethod;
import com.fintrack.domain.enums.TransactionType;
import com.fintrack.dto.account.AccountRequest;
import com.fintrack.dto.account.AccountResponse;
import com.fintrack.dto.account.AccountsSummaryResponse;
import com.fintrack.dto.account.TransferRequest;
import com.fintrack.dto.transaction.TransactionResponse;
import com.fintrack.exception.BadRequestException;
import com.fintrack.exception.ResourceNotFoundException;
import com.fintrack.mapper.TransactionMapper;
import com.fintrack.repository.AccountRepository;
import com.fintrack.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AccountService {

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final UserService userService;
    private final CurrencyService currencyService;
    private final TransactionMapper transactionMapper;

    @Transactional(readOnly = true)
    public AccountsSummaryResponse list(UUID userId) {
        User user = userService.getUserOrThrow(userId);
        List<AccountResponse> accounts = accountRepository
            .findByUserIdAndArchivedFalseOrderByIsDefaultDescNameAsc(userId)
            .stream()
            .map(acc -> toResponse(acc, user.getDefaultCurrency()))
            .toList();

        BigDecimal total = accounts.stream()
            .map(AccountResponse::convertedBalance)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        return new AccountsSummaryResponse(accounts, total, user.getDefaultCurrency());
    }

    @Transactional
    public AccountResponse create(UUID userId, AccountRequest request) {
        User user = userService.getUserOrThrow(userId);
        String currency = request.currency() != null
            ? request.currency().toUpperCase()
            : user.getDefaultCurrency();

        boolean makeDefault = Boolean.TRUE.equals(request.isDefault());
        if (makeDefault) {
            clearExistingDefault(userId);
        }

        Account account = Account.builder()
            .user(user)
            .name(request.name().trim())
            .type(request.type())
            .balance(request.balance() != null ? request.balance() : BigDecimal.ZERO)
            .currency(currency)
            .color(request.color() != null && !request.color().isBlank() ? request.color().trim() : "#6366F1")
            .icon(request.icon() != null && !request.icon().isBlank() ? request.icon().trim() : "wallet")
            .isDefault(makeDefault)
            .build();

        return toResponse(accountRepository.save(account), user.getDefaultCurrency());
    }

    @Transactional
    public AccountResponse update(UUID userId, UUID accountId, AccountRequest request) {
        User user = userService.getUserOrThrow(userId);
        Account account = getOwnedAccountOrThrow(userId, accountId);

        if (Boolean.TRUE.equals(request.isDefault()) && !account.isDefault()) {
            clearExistingDefault(userId);
            account.setDefault(true);
        } else if (Boolean.FALSE.equals(request.isDefault())) {
            account.setDefault(false);
        }

        account.setName(request.name().trim());
        account.setType(request.type());
        if (request.balance() != null) {
            account.setBalance(request.balance());
        }
        if (request.currency() != null) {
            account.setCurrency(request.currency().toUpperCase());
        }
        if (request.color() != null && !request.color().isBlank()) {
            account.setColor(request.color().trim());
        }
        if (request.icon() != null && !request.icon().isBlank()) {
            account.setIcon(request.icon().trim());
        }

        return toResponse(accountRepository.save(account), user.getDefaultCurrency());
    }

    @Transactional
    public void archiveOrDelete(UUID userId, UUID accountId) {
        Account account = getOwnedAccountOrThrow(userId, accountId);
        account.setArchived(true);
        account.setDefault(false);
        accountRepository.save(account);
    }

    @Transactional
    public TransactionResponse transfer(UUID userId, TransferRequest request) {
        if (request.fromAccountId().equals(request.toAccountId())) {
            throw new BadRequestException("Source and destination accounts must be different");
        }
        User user = userService.getUserOrThrow(userId);
        Account from = getOwnedAccountOrThrow(userId, request.fromAccountId());
        Account to = getOwnedAccountOrThrow(userId, request.toAccountId());

        BigDecimal creditedAmount = currencyService.convert(request.amount(), from.getCurrency(), to.getCurrency());
        BigDecimal convertedDefault = currencyService.convert(request.amount(), from.getCurrency(), user.getDefaultCurrency());

        from.setBalance(from.getBalance().subtract(request.amount()));
        to.setBalance(to.getBalance().add(creditedAmount));
        accountRepository.save(from);
        accountRepository.save(to);

        Transaction tx = Transaction.builder()
            .user(user)
            .account(from)
            .destinationAccount(to)
            .type(TransactionType.TRANSFER)
            .amount(request.amount())
            .currency(from.getCurrency())
            .convertedAmount(convertedDefault)
            .paymentMethod(PaymentMethod.BANK_TRANSFER)
            .transactionDate(request.transactionDate() != null ? request.transactionDate() : LocalDate.now())
            .merchant("Transfer to " + to.getName())
            .notes(request.notes())
            .build();

        return transactionMapper.toResponse(transactionRepository.save(tx));
    }

    @Transactional(readOnly = true)
    public Account getOwnedAccountOrThrow(UUID userId, UUID accountId) {
        return accountRepository.findByIdAndUserId(accountId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Account not found"));
    }

    private void clearExistingDefault(UUID userId) {
        accountRepository.findByUserIdAndArchivedFalseOrderByIsDefaultDescNameAsc(userId).stream()
            .filter(Account::isDefault)
            .forEach(a -> {
                a.setDefault(false);
                accountRepository.save(a);
            });
    }

    private AccountResponse toResponse(Account acc, String targetCurrency) {
        BigDecimal converted = currencyService.convert(acc.getBalance(), acc.getCurrency(), targetCurrency);
        return new AccountResponse(
            acc.getId(),
            acc.getName(),
            acc.getType(),
            acc.getBalance(),
            converted,
            acc.getCurrency(),
            acc.getColor(),
            acc.getIcon(),
            acc.isDefault(),
            acc.isArchived(),
            acc.getCreatedAt()
        );
    }
}
