package com.gettogether.calendar.internal;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
class CalendarConnectionMigrationTests {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16");

    @Test
    void installsTableAndPreservesLegacyAndCalendarRowsOnRerun() throws Exception {
        var jdbc = new JdbcTemplate(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        jdbc.execute("CREATE TABLE users (id BIGINT PRIMARY KEY)");
        jdbc.update("INSERT INTO users VALUES (1)");

        String migration = Files.readString(Path.of("../database/migrations/027_add_calendar_connections.sql"));
        jdbc.execute(migration);
        jdbc.update("""
                INSERT INTO calendar_connections (user_id, access_token, refresh_token, expires_at)
                VALUES (1, ?, ?, now())
                """, "dummy-access-token", "dummy-refresh-token");
        var connection = jdbc.queryForMap("SELECT * FROM calendar_connections WHERE user_id = 1");
        assertThat(connection.get("connected_at")).isNotNull();

        jdbc.execute(migration);

        assertThat(jdbc.queryForList("SELECT * FROM calendar_connections")).containsExactly(connection);
        assertThat(jdbc.queryForList("SELECT id FROM users", Long.class)).containsExactly(1L);
    }

    @Test
    void installsPendingStateTableAndPreservesItsRowsOnRerun() throws Exception {
        var jdbc = new JdbcTemplate(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        String migration = Files.readString(Path.of("../database/migrations/027_add_calendar_oauth_states.sql"));
        jdbc.execute(migration);
        UUID id = UUID.randomUUID();
        UUID verifier = UUID.randomUUID();
        jdbc.update("INSERT INTO calendar_oauth_states VALUES (?, ?, now() + interval '5 minutes')", id, verifier);

        jdbc.execute(migration);

        assertThat(jdbc.queryForObject("SELECT browser_verifier FROM calendar_oauth_states WHERE id = ?",
                UUID.class, id)).isEqualTo(verifier);
    }

    @Test
    void backfillsConnectionGenerationsWithoutChangingCredentialsOrRotatingThemOnRerun() throws Exception {
        var dataSource = new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        var jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("CREATE SCHEMA calendar_generation_test");
        dataSource.setSchema("calendar_generation_test");
        jdbc.execute(Files.readString(Path.of("../database/migrations/027_add_calendar_connections.sql")));
        jdbc.update("""
                INSERT INTO calendar_connections (user_id, google_email, access_token, refresh_token, expires_at)
                VALUES (1, 'linked@example.test', 'dummy-access', 'dummy-refresh', now()),
                       (2, null, 'other-access', 'other-refresh', now())
                """);
        String oldFields = "SELECT user_id, google_email, access_token, refresh_token, expires_at, connected_at "
                + "FROM calendar_connections ORDER BY user_id";
        var previousRows = jdbc.queryForList(oldFields);

        String migration = Files.readString(Path.of("../database/migrations/027_add_calendar_connection_generation.sql"));
        jdbc.execute(migration);
        String generations = "SELECT generation FROM calendar_connections ORDER BY user_id";
        var backfilled = jdbc.queryForList(generations, UUID.class);
        assertThat(backfilled).hasSize(2).doesNotContainNull().doesNotHaveDuplicates();

        jdbc.execute(migration);
        assertThat(jdbc.queryForList(generations, UUID.class)).isEqualTo(backfilled);
        assertThat(jdbc.queryForList(oldFields)).isEqualTo(previousRows);
    }
}
