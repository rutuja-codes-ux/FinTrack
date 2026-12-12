package com.fintrack.domain.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "credit_cards")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreditCard extends BaseAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id")
    private Account account;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "last_four", nullable = false, length = 4)
    private String lastFour;

    @Column(name = "credit_limit", nullable = false, precision = 15, scale = 2)
    private BigDecimal creditLimit;

    @Column(name = "current_balance", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal currentBalance = BigDecimal.ZERO;

    @Column(name = "statement_balance", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal statementBalance = BigDecimal.ZERO;

    @Column(name = "minimum_due", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal minimumDue = BigDecimal.ZERO;

    @Column(name = "billing_cycle_day", nullable = false)
    private Integer billingCycleDay;

    @Column(name = "due_day", nullable = false)
    private Integer dueDay;

    @Column(nullable = false, length = 3)
    @Builder.Default
    private String currency = "USD";

    @Column(nullable = false, length = 20)
    @Builder.Default
    private String color = "#6366F1";
}
