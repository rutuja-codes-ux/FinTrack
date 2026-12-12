package com.fintrack;

import com.fintrack.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class SchemaMigrationIntegrationTest {

    @Autowired private UserRepository userRepository;
    @Autowired private AccountRepository accountRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private TransactionRepository transactionRepository;
    @Autowired private BudgetRepository budgetRepository;
    @Autowired private RecurringRuleRepository recurringRuleRepository;
    @Autowired private GoalRepository goalRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private SplitGroupRepository splitGroupRepository;
    @Autowired private SplitExpenseRepository splitExpenseRepository;

    @BeforeEach
    void clean() {
        userRepository.deleteAll();
    }

    @Test
    void contextLoadsAndSchemaValidates() {
        assertThat(userRepository.count()).isZero();
        assertThat(accountRepository.count()).isZero();
        assertThat(categoryRepository.count()).isZero();
        assertThat(transactionRepository.count()).isZero();
        assertThat(budgetRepository.count()).isZero();
        assertThat(recurringRuleRepository.count()).isZero();
        assertThat(goalRepository.count()).isZero();
        assertThat(notificationRepository.count()).isZero();
        assertThat(splitGroupRepository.count()).isZero();
        assertThat(splitExpenseRepository.count()).isZero();
    }
}
