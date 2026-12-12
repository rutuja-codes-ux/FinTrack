package com.fintrack.domain.entity;

import com.fintrack.domain.enums.GoalStatus;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "goals")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Goal extends BaseAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(name = "target_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal targetAmount;

    @Column(name = "current_amount", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal currentAmount = BigDecimal.ZERO;

    @Column(nullable = false, length = 3)
    @Builder.Default
    private String currency = "USD";

    @Column(name = "target_date", nullable = false)
    private LocalDate targetDate;

    @Column(name = "category_label", length = 60)
    private String categoryLabel;

    @Column(nullable = false, length = 20)
    @Builder.Default
    private String color = "#10B981";

    @Column(nullable = false, length = 40)
    @Builder.Default
    private String icon = "target";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private GoalStatus status = GoalStatus.ACTIVE;

    @Column(name = "auto_allocate_percent", nullable = false, precision = 5, scale = 2)
    @Builder.Default
    private BigDecimal autoAllocatePercent = BigDecimal.ZERO;

    @Column(name = "is_emergency_fund", nullable = false)
    @Builder.Default
    private boolean emergencyFund = false;
}
