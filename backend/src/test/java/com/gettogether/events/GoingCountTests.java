package com.gettogether.events;

import com.gettogether.TestJwtTokens;
import com.gettogether.TestcontainersConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class GoingCountTests {

    private static final long FIRST_USER = 1L;
    private static final long SECOND_USER = 2L;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestJwtTokens tokens;

    @Autowired
    private JdbcTemplate jdbc;

    private Long eventId;

    @BeforeEach
    void createEvent() {
        eventId = jdbc.queryForObject("""
                INSERT INTO events (title, category, starts_at, ends_at, city, location_name, capacity, organizer_id)
                VALUES ('Going count test', 'OTHER', now() + interval '1 day', now() + interval '2 days',
                        'Cluj-Napoca', 'Test location', 10, ?)
                RETURNING id
                """, Long.class, FIRST_USER);
    }

    @AfterEach
    void removeTestEvent() {
        jdbc.update("DELETE FROM participations WHERE event_id = ?", eventId);
        jdbc.update("DELETE FROM events WHERE id = ?", eventId);
    }

    @Test
    void startsAtZero() {
        assertThat(storedCount()).isZero();
    }

    @Test
    void followsJoiningLeavingAndChangingStatus() throws Exception {
        setStatus(FIRST_USER, "GOING");
        assertThat(storedCount()).isEqualTo(1);

        setStatus(SECOND_USER, "GOING");
        assertThat(storedCount()).isEqualTo(2);

        setStatus(SECOND_USER, "NOT_INTERESTED");
        assertThat(storedCount()).isEqualTo(1);

        mockMvc.perform(delete(url()).header(HttpHeaders.AUTHORIZATION, tokens.bearer(FIRST_USER)))
                .andExpect(status().is2xxSuccessful());
        assertThat(storedCount()).isZero();
    }

    @Test
    void repeatedJoinsDoNotCountTwice() throws Exception {
        setStatus(FIRST_USER, "GOING");
        setStatus(FIRST_USER, "GOING");

        assertThat(storedCount()).isEqualTo(1);
    }

    @Test
    void isWhatTheListReports() throws Exception {
        setStatus(FIRST_USER, "GOING");
        setStatus(SECOND_USER, "GOING");

        mockMvc.perform(get("/events").param("size", "200").param("hideJoined", "false")
                        .header(HttpHeaders.AUTHORIZATION, tokens.bearer(FIRST_USER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id==" + eventId + ")].goingCount").value(2));
    }

    private void setStatus(long userId, String participationStatus) throws Exception {
        mockMvc.perform(put(url()).header(HttpHeaders.AUTHORIZATION, tokens.bearer(userId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"" + participationStatus + "\"}"))
                .andExpect(status().isOk());
    }

    private int storedCount() {
        return jdbc.queryForObject("SELECT going_count FROM events WHERE id = ?", Integer.class, eventId);
    }

    private String url() {
        return "/events/" + eventId + "/participation";
    }
}
