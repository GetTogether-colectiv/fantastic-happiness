package com.gettogether.recap.internal;

import com.gettogether.TestJwtTokens;
import com.gettogether.TestcontainersConfiguration;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Asks the real Gemini, so it runs only where a key is set, and spends that key's quota. */
@SpringBootTest(properties = "app.ai.gemini.api-key=${GEMINI_API_KEY}")
@EnabledIfEnvironmentVariable(named = "GEMINI_API_KEY", matches = ".+")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class RealGeminiWrappedTests {

    private static final String EMAIL = "real-gemini-wrapped@example.com";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestJwtTokens tokens;

    @Autowired
    private JdbcTemplate jdbc;

    @AfterEach
    void removeTestData() {
        jdbc.update("DELETE FROM events WHERE organizer_id IN (SELECT id FROM users WHERE email = ?)", EMAIL);
        jdbc.update("DELETE FROM users WHERE email = ?", EMAIL);
    }

    @Test
    void writesAWrappedThatPassesOurRulesAboutTheEventsAttended() throws Exception {
        Long userId = jdbc.queryForObject(
                "INSERT INTO users (display_name, email, password_hash) VALUES ('Real Gemini', ?, 'x') RETURNING id",
                Long.class, EMAIL);
        List<String> titles = List.of("Sunrise ridge hike", "Riverside climbing day", "Forest night walk");
        for (int day = 0; day < titles.size(); day++) {
            attend(userId, titles.get(day), day + 1);
        }

        String wrapped = generatedFor(userId);

        assertThat(JsonPath.<String>read(wrapped, "$.wrapped.provider")).isEqualTo("gemini");
        assertThat(JsonPath.<Integer>read(wrapped, "$.wrapped.eventsAttended")).isEqualTo(3);
        assertThat(JsonPath.<List<String>>read(wrapped, "$.wrapped.pages[*].kind"))
                .containsExactly("MAIN_TYPE", "NUMBERS", "MEMORIES");
        assertThat(JsonPath.<List<String>>read(wrapped, "$.wrapped.pages[2].events[*].title"))
                .isNotEmpty()
                .isSubsetOf(titles);
    }

    /** Asking again after a failure starts a new job, which rides out an overloaded model. */
    private String generatedFor(Long userId) {
        AtomicReference<String> body = new AtomicReference<>();
        await().atMost(Duration.ofMinutes(5)).pollInterval(Duration.ofSeconds(5)).until(() -> {
            String current = call(userId, false);
            String state = JsonPath.read(current, "$.status");
            if (state.equals("NONE") || state.equals("FAILED")) {
                call(userId, true);
            }
            body.set(current);
            return state.equals("READY");
        });
        return body.get();
    }

    private String call(Long userId, boolean start) throws Exception {
        return mockMvc.perform((start ? post("/me/wrapped") : get("/me/wrapped"))
                        .header(HttpHeaders.AUTHORIZATION, tokens.bearer(userId)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private void attend(Long userId, String title, int day) {
        Long eventId = jdbc.queryForObject("""
                INSERT INTO events (title, category, starts_at, ends_at, city, location_name, organizer_id, status)
                VALUES (?, 'OUTDOORS',
                        date_trunc('year', now() - interval '1 month') + ? * interval '1 day',
                        date_trunc('year', now() - interval '1 month') + ? * interval '1 day' + interval '3 hours',
                        'Cluj-Napoca', 'Park', ?, 'PUBLISHED')
                RETURNING id
                """, Long.class, title, day, day, userId);
        jdbc.update("INSERT INTO participations (user_id, event_id, status) VALUES (?, ?, 'GOING')", userId, eventId);
    }
}
