package com.ipdeon;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class DatabaseSetupTest {
    @Container
    @ServiceConnection
    static final MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Test
    void migratesEmptyDatabase(@Autowired JdbcTemplate jdbc) {
        assertThat(jdbc.queryForList(
                "SELECT version FROM flyway_schema_history WHERE success = 1 ORDER BY installed_rank",
                String.class)).startsWith("1", "2");
    }

    @Test
    void persistsSession(@Autowired SessionRepository<?> sessions) {
        verifySession(sessions);
    }

    private static <S extends Session> void verifySession(SessionRepository<S> sessions) {
        S session = sessions.createSession();
        session.setAttribute("marker", "ipdeon");
        sessions.save(session);
        S stored = sessions.findById(session.getId());
        assertThat(stored).isNotNull();
        assertThat(stored.getMaxInactiveInterval()).isEqualTo(Duration.ofDays(7));
        assertThat(stored.<String>getAttribute("marker")).isEqualTo("ipdeon");
    }
}
