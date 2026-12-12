package com.fintrack;

import com.fintrack.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies Flyway migrations and JPA schema validation against a real PostgreSQL container when Docker is available.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class PostgresTestcontainerIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private UserRepository userRepository;

    @Test
    void flywayAndHibernateValidateOnRealPostgres() {
        assertThat(postgres.isRunning()).isTrue();
        assertThat(userRepository.count()).isZero();
    }
}
