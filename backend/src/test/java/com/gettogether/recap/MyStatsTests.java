package com.gettogether.recap;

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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.util.ArrayList;
import java.util.List;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class MyStatsTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestJwtTokens tokens;

    @Autowired
    private JdbcTemplate jdbc;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> eventIds = new ArrayList<>();
    private Long userId;
    private Long friendId;

    @BeforeEach
    void createUsers() {
        userId = insertUser("Stats User", "stats-user@example.com");
        friendId = insertUser("Stats Friend", "stats-friend@example.com");
        jdbc.update("INSERT INTO friendships (requester_id, addressee_id, status) VALUES (?, ?, 'ACCEPTED')",
                userId, friendId);
    }

    @AfterEach
    void removeTestData() {
        for (Long eventId : eventIds) {
            jdbc.update("DELETE FROM posts WHERE event_id = ?", eventId);
            jdbc.update("DELETE FROM participations WHERE event_id = ?", eventId);
            jdbc.update("DELETE FROM events WHERE id = ?", eventId);
        }
        for (Long id : userIds) {
            jdbc.update("DELETE FROM friendships WHERE requester_id = ? OR addressee_id = ?", id, id);
            jdbc.update("DELETE FROM users WHERE id = ?", id);
        }
    }

    @Test
    void returnsStatsOfEndedEventsTheUserWasGoingTo() throws Exception {
        // Times are UTC; Bucharest is UTC+2 in November, so 19:00Z is 21:00 local.
        long friday1 = insertEvent("MUSIC", "2025-11-07T19:00:00Z", "2025-11-07T22:00:00Z", "Form Space");
        long friday2 = insertEvent("MUSIC", "2025-11-14T19:00:00Z", "2025-11-14T21:00:00Z", "Form Space");
        long sunday = insertEvent("SPORTS", "2025-11-16T08:00:00Z", "2025-11-16T10:00:00Z", "Central Park");
        long upcoming = insertUpcomingEvent();
        long skipped = insertEvent("FOOD", "2025-11-20T10:00:00Z", "2025-11-20T12:00:00Z", "Bistro");

        for (long eventId : List.of(friday1, friday2, sunday, upcoming)) {
            participate(userId, eventId, "GOING");
        }
        participate(userId, skipped, "NOT_INTERESTED");
        participate(friendId, friday1, "GOING");
        participate(friendId, friday2, "GOING");
        rate(friday1, 4);
        rate(friday2, 5);

        mockMvc.perform(get("/me/stats").header(HttpHeaders.AUTHORIZATION, tokens.bearer(userId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unlocked").value(true))
                .andExpect(jsonPath("$.philus.type").value("MELOMANIAC"))
                .andExpect(jsonPath("$.philus.name").value("Melomaniac"))
                .andExpect(jsonPath("$.philus.reason").value("Music is your top category (2 of your 3 events)"))
                .andExpect(jsonPath("$.animus.type").value("NIGHT_OWL"))
                .andExpect(jsonPath("$.animus.name").value("Night Owl"))
                .andExpect(jsonPath("$.animus.reason").value("2 of your 3 events started at or after 20:00"))
                .andExpect(jsonPath("$.eventsAttended").value(3))
                .andExpect(jsonPath("$.hoursSpent").value(7))
                .andExpect(jsonPath("$.favoriteCategory.category").value("MUSIC"))
                .andExpect(jsonPath("$.favoriteCategory.events").value(2))
                .andExpect(jsonPath("$.favoriteWeekday").value("FRIDAY"))
                .andExpect(jsonPath("$.topLocation.name").value("Form Space"))
                .andExpect(jsonPath("$.topLocation.visits").value(2))
                .andExpect(jsonPath("$.averageRating").value(4.5))
                .andExpect(jsonPath("$.buddy.userId").value(friendId))
                .andExpect(jsonPath("$.buddy.name").value("Stats Friend"))
                .andExpect(jsonPath("$.buddy.sharedEvents").value(2))
                .andExpect(jsonPath("$.rightSwipePercent").value(80))
                .andExpect(jsonPath("$.categoryCounts.MUSIC").value(2))
                .andExpect(jsonPath("$.categoryCounts.SPORTS").value(1));
    }

    @Test
    void returnsNullForFieldsWithoutData() throws Exception {
        for (String day : List.of("2025-11-03", "2025-11-04", "2025-11-05")) {
            participate(userId, insertEvent("TECH", day + "T14:00:00Z", day + "T16:00:00Z", "Hub"), "GOING");
        }

        mockMvc.perform(get("/me/stats").header(HttpHeaders.AUTHORIZATION, tokens.bearer(userId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unlocked").value(true))
                .andExpect(jsonPath("$.averageRating").value(nullValue()))
                .andExpect(jsonPath("$.buddy").value(nullValue()));
    }

    @Test
    void isLockedWithFewerThanThreeAttendedEvents() throws Exception {
        participate(userId, insertEvent("ART", "2025-11-03T14:00:00Z", "2025-11-03T16:00:00Z", "Gallery"), "GOING");
        participate(userId, insertEvent("ART", "2025-11-04T14:00:00Z", "2025-11-04T16:00:00Z", "Gallery"), "GOING");
        participate(userId, insertUpcomingEvent(), "GOING");

        mockMvc.perform(get("/me/stats").header(HttpHeaders.AUTHORIZATION, tokens.bearer(userId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unlocked").value(false))
                .andExpect(jsonPath("$.eventsAttended").value(2))
                .andExpect(jsonPath("$.philus").doesNotExist())
                .andExpect(jsonPath("$.animus").doesNotExist());
    }

    @Test
    void requiresALoggedInUser() throws Exception {
        mockMvc.perform(get("/me/stats")).andExpect(status().isUnauthorized());
    }

    private Long insertUser(String name, String email) {
        Long id = jdbc.queryForObject("""
                INSERT INTO users (display_name, email, password_hash) VALUES (?, ?, 'not-used')
                RETURNING id
                """, Long.class, name, email);
        userIds.add(id);
        return id;
    }

    private long insertEvent(String category, String startsAt, String endsAt, String location) {
        Long id = jdbc.queryForObject("""
                INSERT INTO events (title, category, starts_at, ends_at, city, location_name, organizer_id)
                VALUES ('Stats test', ?, CAST(? AS timestamptz), CAST(? AS timestamptz), 'Cluj-Napoca', ?, ?)
                RETURNING id
                """, Long.class, category, startsAt, endsAt, location, userId);
        eventIds.add(id);
        return id;
    }

    private long insertUpcomingEvent() {
        Long id = jdbc.queryForObject("""
                INSERT INTO events (title, category, starts_at, ends_at, city, location_name, organizer_id)
                VALUES ('Stats test', 'MUSIC', now() + interval '1 day', now() + interval '1 day 2 hours',
                        'Cluj-Napoca', 'Form Space', ?)
                RETURNING id
                """, Long.class, userId);
        eventIds.add(id);
        return id;
    }

    private void participate(long user, long eventId, String status) {
        jdbc.update("INSERT INTO participations (user_id, event_id, status) VALUES (?, ?, ?)", user, eventId, status);
    }

    private void rate(long eventId, int rating) {
        jdbc.update("INSERT INTO posts (user_id, event_id, rating, text) VALUES (?, ?, ?, 'Nice')",
                userId, eventId, rating);
    }
}
