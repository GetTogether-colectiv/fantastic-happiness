package com.gettogether.calendar.internal;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.nio.file.Files;
import java.nio.file.Path;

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
}
