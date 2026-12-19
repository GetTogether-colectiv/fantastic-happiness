package com.gettogether.planner;

import com.gettogether.TestJwtTokens;
import com.gettogether.TestcontainersConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.UUID;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class PlannerTests {

    private static final long USER_ID = 18L;
    private static final ZoneId BUCHAREST = ZoneId.of("Europe/Bucharest");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestJwtTokens tokens;

    @Autowired
    private JdbcTemplate jdbc;

    private final String city = "Planner-" + UUID.randomUUID();
    private final LocalDate day = LocalDate.now(BUCHAREST).plusDays(7);

    @AfterEach
    void removeEvents() {
        jdbc.update("DELETE FROM participations WHERE event_id IN (SELECT id FROM events WHERE city = ?)", city);
        jdbc.update("DELETE FROM events WHERE city = ?", city);
    }

    @Test
    void plansNonOverlappingStopsAroundTheJoinedOnesWithTheWalkBetweenThem() throws Exception {
        long joined = insert("joined", "15:00", "17:00", 46.7700);
        insert("clashing", "16:00", "18:00", 46.7700);
        insert("lunch", "12:00", "14:00", 46.7781);
        insert("too late", "22:30", "23:30", 46.7700);
        jdbc.update("INSERT INTO participations (user_id, event_id, status) VALUES (?, ?, 'GOING')", USER_ID, joined);

        mockMvc.perform(planner())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stops[*].event.title", contains("lunch", "joined")))
                .andExpect(jsonPath("$.stops[*].alreadyGoing", contains(false, true)))
                .andExpect(jsonPath("$.stops[0].walkMinutesFromPrevious", nullValue()))
                .andExpect(jsonPath("$.stops[1].walkMinutesFromPrevious").value(11))
                .andExpect(jsonPath("$.stops[1].distanceFromPreviousKm").value(0.9));
    }

    @Test
    void triesAgainWithoutTheSuggestedEventsButKeepsTheJoinedOnes() throws Exception {
        long joined = insert("joined", "15:00", "17:00", 46.7700);
        long lunch = insert("lunch", "12:00", "14:00", 46.7700);
        insert("brunch", "11:00", "13:00", 46.7700);
        jdbc.update("INSERT INTO participations (user_id, event_id, status) VALUES (?, ?, 'GOING')", USER_ID, joined);

        mockMvc.perform(planner().param("exclude", lunch + "," + joined))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stops[*].event.title", contains("brunch", "joined")));
    }

    @Test
    void rejectsAWindowThatEndsBeforeItStarts() throws Exception {
        mockMvc.perform(planner().param("from", "18:00").param("to", "09:00"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void listsOnlyCitiesWithUpcomingEventsWhenAsked() throws Exception {
        insert("upcoming", "12:00", "13:00", null);
        String pastCity = city + "-past";
        jdbc.update("""
                INSERT INTO events (title, category, starts_at, ends_at, city, location_name, going_count, organizer_id)
                VALUES ('past', 'MUSIC', now() - interval '2 days', now() - interval '1 day', ?, 'Somewhere', 0, 1)
                """, pastCity);
        try {
            mockMvc.perform(authorized(get("/events/cities").param("upcoming", "true")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasItem(city)))
                    .andExpect(jsonPath("$", not(hasItem(pastCity))));
            mockMvc.perform(authorized(get("/events/cities")))
                    .andExpect(jsonPath("$", hasItem(pastCity)));
        } finally {
            jdbc.update("DELETE FROM events WHERE city = ?", pastCity);
        }
    }

    private MockHttpServletRequestBuilder planner() {
        return authorized(get("/planner").param("city", city).param("date", day.toString()));
    }

    private MockHttpServletRequestBuilder authorized(MockHttpServletRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, tokens.bearer(USER_ID));
    }

    private long insert(String title, String startsAt, String endsAt, Double latitude) {
        return jdbc.queryForObject("""
                INSERT INTO events (title, category, starts_at, ends_at, city, location_name, latitude, longitude,
                                    going_count, organizer_id)
                VALUES (?, 'MUSIC', ?, ?, ?, 'Somewhere', ?, ?, 0, 1)
                RETURNING id
                """, Long.class, title, at(startsAt), at(endsAt), city, latitude, latitude == null ? null : 23.59);
    }

    private Timestamp at(String time) {
        return Timestamp.from(day.atTime(LocalTime.parse(time)).atZone(BUCHAREST).toInstant());
    }
}
