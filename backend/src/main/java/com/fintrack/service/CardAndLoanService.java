package com.fintrack.service;

import com.fintrack.domain.entity.Account;
import com.fintrack.domain.entity.CreditCard;
import com.fintrack.domain.entity.Loan;
import com.fintrack.domain.entity.User;
import com.fintrack.dto.finance.Phase4Dtos;
import com.fintrack.exception.ResourceNotFoundException;
import com.fintrack.repository.AccountRepository;
import com.fintrack.repository.CreditCardRepository;
import com.fintrack.repository.LoanRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Manages credit cards (utilization, due alerts, payments) and loans/EMIs (amortization & prepayment simulator).
 */
@Service
@RequiredArgsConstructor
public class CardAndLoanService {

    private final CreditCardRepository cardRepository;
    private final LoanRepository loanRepository;
    private final AccountRepository accountRepository;
    private final AccountService accountService;
    private final UserService userService;
    private final CurrencyService currencyService;

    @Transactional(readOnly = true)
    public List<Phase4Dtos.CreditCardResponse> listCards(UUID userId) {
        return cardRepository.findByUserIdOrderByCreatedAtAsc(userId).stream()
            .map(this::toCardResponse)
            .toList();
    }

    @Transactional
    public Phase4Dtos.CreditCardResponse createCard(UUID userId, Phase4Dtos.CreditCardRequest req) {
        User user = userService.getUserOrThrow(userId);
        Account linked = req.accountId() != null ? accountService.getOwnedAccountOrThrow(userId, req.accountId()) : null;
        CreditCard card = cardRepository.save(CreditCard.builder()
            .user(user)
            .account(linked)
            .name(req.name().trim())
            .lastFour(req.lastFour())
            .creditLimit(req.creditLimit())
            .currentBalance(req.currentBalance())
            .statementBalance(req.statementBalance() != null ? req.statementBalance() : req.currentBalance())
            .minimumDue(req.minimumDue() != null ? req.minimumDue() : BigDecimal.ZERO)
            .billingCycleDay(req.billingCycleDay())
            .dueDay(req.dueDay())
            .currency(req.currency() != null ? req.currency().toUpperCase() : user.getDefaultCurrency())
            .color(req.color() != null && !req.color().isBlank() ? req.color() : "#6366F1")
            .build());
        return toCardResponse(card);
    }

    @Transactional
    public Phase4Dtos.CreditCardResponse payCard(UUID userId, UUID cardId, Phase4Dtos.CardPaymentRequest req) {
        CreditCard card = cardRepository.findByIdAndUserId(cardId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Credit card not found"));

        if (req.sourceAccountId() != null) {
            Account source = accountService.getOwnedAccountOrThrow(userId, req.sourceAccountId());
            BigDecimal debit = currencyService.convert(req.amount(), card.getCurrency(), source.getCurrency());
            source.setBalance(source.getBalance().subtract(debit));
            accountRepository.save(source);
        }

        card.setCurrentBalance(card.getCurrentBalance().subtract(req.amount()).max(BigDecimal.ZERO));
        card.setStatementBalance(card.getStatementBalance().subtract(req.amount()).max(BigDecimal.ZERO));
        card.setMinimumDue(card.getMinimumDue().subtract(req.amount()).max(BigDecimal.ZERO));
        return toCardResponse(cardRepository.save(card));
    }

    @Transactional
    public void deleteCard(UUID userId, UUID cardId) {
        CreditCard card = cardRepository.findByIdAndUserId(cardId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Credit card not found"));
        cardRepository.delete(card);
    }

    @Transactional(readOnly = true)
    public List<Phase4Dtos.LoanResponse> listLoans(UUID userId) {
        return loanRepository.findByUserIdOrderByNextDueDateAsc(userId).stream()
            .map(this::toLoanResponse)
            .toList();
    }

    @Transactional
    public Phase4Dtos.LoanResponse createLoan(UUID userId, Phase4Dtos.LoanRequest req) {
        User user = userService.getUserOrThrow(userId);
        BigDecimal emi = req.emiAmount() != null && req.emiAmount().compareTo(BigDecimal.ZERO) > 0
            ? req.emiAmount()
            : computeEmi(req.principalAmount(), req.annualInterestRate(), req.tenureMonths());

        LocalDate start = req.startDate() != null ? req.startDate() : LocalDate.now();
        LocalDate nextDue = req.nextDueDate() != null ? req.nextDueDate() : start.plusMonths(1);

        Loan loan = loanRepository.save(Loan.builder()
            .user(user)
            .name(req.name().trim())
            .lender(req.lender())
            .principalAmount(req.principalAmount())
            .remainingPrincipal(req.remainingPrincipal() != null ? req.remainingPrincipal() : req.principalAmount())
            .annualInterestRate(req.annualInterestRate())
            .tenureMonths(req.tenureMonths())
            .emiAmount(emi)
            .startDate(start)
            .nextDueDate(nextDue)
            .currency(req.currency() != null ? req.currency().toUpperCase() : user.getDefaultCurrency())
            .status("ACTIVE")
            .build());
        return toLoanResponse(loan);
    }

    @Transactional(readOnly = true)
    public Phase4Dtos.PrepaymentSimulationResponse simulatePrepayment(
        UUID userId, UUID loanId, BigDecimal extraMonthly, BigDecimal lumpSum
    ) {
        Loan loan = loanRepository.findByIdAndUserId(loanId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Loan not found"));

        var base = runAmortization(loan.getRemainingPrincipal(), loan.getAnnualInterestRate(), loan.getEmiAmount(), BigDecimal.ZERO, loan.getNextDueDate(), 360);
        BigDecimal startPrincipal = loan.getRemainingPrincipal().subtract(lumpSum != null ? lumpSum : BigDecimal.ZERO).max(BigDecimal.ZERO);
        var accelerated = runAmortization(startPrincipal, loan.getAnnualInterestRate(), loan.getEmiAmount(), extraMonthly != null ? extraMonthly : BigDecimal.ZERO, loan.getNextDueDate(), 360);

        BigDecimal baseInt = base.totalInterest();
        BigDecimal newInt = accelerated.totalInterest();
        BigDecimal saved = baseInt.subtract(newInt).max(BigDecimal.ZERO);

        return new Phase4Dtos.PrepaymentSimulationResponse(
            baseInt,
            newInt,
            saved,
            base.rows().size(),
            accelerated.rows().size(),
            Math.max(0, base.rows().size() - accelerated.rows().size())
        );
    }

    @Transactional
    public void deleteLoan(UUID userId, UUID loanId) {
        Loan loan = loanRepository.findByIdAndUserId(loanId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Loan not found"));
        loanRepository.delete(loan);
    }

    private Phase4Dtos.CreditCardResponse toCardResponse(CreditCard c) {
        double util = c.getCreditLimit().compareTo(BigDecimal.ZERO) > 0
            ? Math.round(c.getCurrentBalance().multiply(BigDecimal.valueOf(100))
                .divide(c.getCreditLimit(), 2, RoundingMode.HALF_UP).doubleValue() * 10.0) / 10.0
            : 0.0;

        LocalDate today = LocalDate.now();
        YearMonth ym = YearMonth.from(today);
        int clampedDay = Math.min(c.getDueDay(), ym.lengthOfMonth());
        LocalDate dueDate = ym.atDay(clampedDay);
        if (dueDate.isBefore(today)) {
            YearMonth next = ym.plusMonths(1);
            dueDate = next.atDay(Math.min(c.getDueDay(), next.lengthOfMonth()));
        }
        long daysToDue = ChronoUnit.DAYS.between(today, dueDate);
        boolean minAlert = c.getMinimumDue().compareTo(BigDecimal.ZERO) > 0 && daysToDue <= 5;

        return new Phase4Dtos.CreditCardResponse(
            c.getId(), c.getName(), c.getLastFour(), c.getCreditLimit(), c.getCurrentBalance(),
            c.getStatementBalance(), c.getMinimumDue(), util, c.getBillingCycleDay(), c.getDueDay(),
            dueDate, daysToDue, minAlert, c.getCurrency(), c.getColor()
        );
    }

    private Phase4Dtos.LoanResponse toLoanResponse(Loan l) {
        double paidPct = l.getPrincipalAmount().compareTo(BigDecimal.ZERO) > 0
            ? Math.max(0.0, Math.min(100.0, Math.round(l.getPrincipalAmount().subtract(l.getRemainingPrincipal())
                .multiply(BigDecimal.valueOf(100))
                .divide(l.getPrincipalAmount(), 2, RoundingMode.HALF_UP).doubleValue() * 10.0) / 10.0))
            : 0.0;

        var sim = runAmortization(l.getRemainingPrincipal(), l.getAnnualInterestRate(), l.getEmiAmount(), BigDecimal.ZERO, l.getNextDueDate(), 12);
        return new Phase4Dtos.LoanResponse(
            l.getId(), l.getName(), l.getLender(), l.getPrincipalAmount(), l.getRemainingPrincipal(),
            l.getAnnualInterestRate(), l.getTenureMonths(), l.getEmiAmount(), l.getStartDate(),
            l.getNextDueDate(), l.getCurrency(), l.getStatus(), paidPct, sim.rows()
        );
    }

    private BigDecimal computeEmi(BigDecimal principal, BigDecimal annualRatePct, int months) {
        if (annualRatePct.compareTo(BigDecimal.ZERO) == 0) {
            return principal.divide(BigDecimal.valueOf(months), 2, RoundingMode.HALF_UP);
        }
        double r = annualRatePct.doubleValue() / 12.0 / 100.0;
        double p = principal.doubleValue();
        double pow = Math.pow(1 + r, months);
        double emi = (p * r * pow) / (pow - 1);
        return BigDecimal.valueOf(emi).setScale(2, RoundingMode.HALF_UP);
    }

    private record AmortizationResult(List<Phase4Dtos.AmortizationRow> rows, BigDecimal totalInterest) {}

    private AmortizationResult runAmortization(
        BigDecimal balance, BigDecimal annualRatePct, BigDecimal emi, BigDecimal extraMonthly, LocalDate startDue, int maxMonths
    ) {
        List<Phase4Dtos.AmortizationRow> rows = new ArrayList<>();
        BigDecimal monthlyRate = annualRatePct.divide(BigDecimal.valueOf(1200), 8, RoundingMode.HALF_UP);
        BigDecimal totalInterest = BigDecimal.ZERO;
        BigDecimal remaining = balance;

        for (int m = 1; m <= maxMonths && remaining.compareTo(BigDecimal.ZERO) > 0; m++) {
            BigDecimal interest = remaining.multiply(monthlyRate).setScale(2, RoundingMode.HALF_UP);
            BigDecimal payment = emi.add(extraMonthly);
            if (payment.compareTo(interest) <= 0 && monthlyRate.compareTo(BigDecimal.ZERO) > 0) {
                payment = interest.add(BigDecimal.ONE);
            }
            BigDecimal principalPaid = payment.subtract(interest);
            if (principalPaid.compareTo(remaining) > 0) {
                principalPaid = remaining;
                payment = principalPaid.add(interest);
            }
            remaining = remaining.subtract(principalPaid).max(BigDecimal.ZERO);
            totalInterest = totalInterest.add(interest);
            rows.add(new Phase4Dtos.AmortizationRow(m, startDue.plusMonths(m - 1L), payment, principalPaid, interest, remaining));
        }
        return new AmortizationResult(rows, totalInterest.setScale(2, RoundingMode.HALF_UP));
    }
}
