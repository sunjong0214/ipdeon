package com.ipdeon;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@EnabledIf("databaseAvailable")
class DatabaseSetupTest extends MySqlTest {
    @Test
    void migratesEmptyDatabase(@Autowired JdbcTemplate jdbc) {
        assertThat(jdbc.queryForList(
                "SELECT version FROM flyway_schema_history WHERE success = 1 ORDER BY installed_rank",
                String.class)).startsWith("1", "2", "3");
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
