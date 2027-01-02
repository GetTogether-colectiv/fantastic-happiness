package com.gettogether.moderation.internal;

import com.gettogether.TestJwtTokens;
import com.gettogether.TestcontainersConfiguration;
import com.gettogether.ai.AiProvider;
import com.gettogether.ai.AiProviders;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ModerationTests.FakeAi.class})
class ModerationTests {

    /** The fake model decides by the words in the event. */
    private static final String SPAM = "SPAMWORD";
    private static final String BROKEN = "BREAKTHEAI";
    private static final String PREFIX = "Moderation test";
    private static final String CITY = "Moderationville";
    private static final long ORGANIZER = 2L;
    private static final long STRANGER = 4L;
    private static final long ADMIN = 3L;
    private static final Duration WAIT = Duration.ofSeconds(10);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestJwtTokens tokens;

    @Autowired
    private JdbcTemplate jdbc;

    @TestConfiguration
    static class FakeAi {

        @Bean
        @Primary
        AiProviders fakeProviders() {
            ChatModel model = prompt -> {
                String text = prompt.getUserMessage().getText();
                if (text.contains(BROKEN)) {
                    throw new IllegalStateException("model is down");
                }
                String decision = text.contains(SPAM) ? "SUSPICIOUS" : "OK";
                return new ChatResponse(List.of(new Generation(new AssistantMessage(
                        "{\"decision\":\"%s\",\"reason\":\"Looks like advertising\"}".formatted(decision)))));
            };
            ChatClient client = ChatClient.create(model);
            return new AiProviders(List.of(new AiProvider("fake", client, client, true)), Duration.ofHours(1));
        }
    }

    @BeforeEach
    void makeAdmin() {
        jdbc.update("UPDATE users SET role = 'ADMIN' WHERE id = ?", ADMIN);
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM events WHERE title LIKE ?", PREFIX + "%");
        jdbc.update("UPDATE users SET role = 'USER' WHERE id = ?", ADMIN);
    }

    @Test
    void publishesAnEventTheAiApproves() throws Exception {
        long id = create("A board game evening");

        awaitStatus(id, "PUBLISHED");
        as(STRANGER, get("/events/{id}", id)).andExpect(status().isOk());
        as(STRANGER, get("/events").param("city", CITY))
                .andExpect(jsonPath("$.content[*].id").value(hasItem((int) id)));
        as(STRANGER, get("/events/cities")).andExpect(jsonPath("$").value(hasItem(CITY)));
    }

    @Test
    void keepsASuspiciousEventHiddenFromEveryoneElseAndQueuesItWithTheReason() throws Exception {
        long id = create(SPAM);

        awaitQueued(id);
        as(STRANGER, get("/events/{id}", id)).andExpect(status().isNotFound());
        as(STRANGER, get("/events").param("city", CITY))
                .andExpect(jsonPath("$.content[*].id").value(not(hasItem((int) id))));
        as(STRANGER, get("/events").param("q", PREFIX))
                .andExpect(jsonPath("$.content[*].id").value(not(hasItem((int) id))));
        as(STRANGER, get("/events/cities")).andExpect(jsonPath("$").value(not(hasItem(CITY))));
        as(STRANGER, put("/events/{id}/participation", id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"GOING\"}")).andExpect(status().isNotFound());

        as(ORGANIZER, get("/events/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.rejectionReason").doesNotExist());
        as(ORGANIZER, get("/me/organized-events"))
                .andExpect(jsonPath("$[0].id").value((int) id))
                .andExpect(jsonPath("$[0].status").value("PENDING"));
        as(ADMIN, get("/events/{id}", id)).andExpect(status().isOk());
        as(ADMIN, get("/admin/events/review"))
                .andExpect(jsonPath("$[?(@.id == %d)].reason", id).value("Looks like advertising"));
        as(STRANGER, get("/admin/events/review")).andExpect(status().isForbidden());
    }

    @Test
    void leavesTheDecisionToAnAdminWhenTheAiFails() throws Exception {
        long id = create(BROKEN);

        awaitQueued(id);
        assertThat(column(id, "status")).isEqualTo("PENDING");
        assertThat(column(id, "review_reason")).isEqualTo(EventModerator.UNAVAILABLE);
    }

    @Test
    void anAdminApprovesOnlyTheVersionTheyWereShown() throws Exception {
        long id = create(SPAM);
        awaitQueued(id);

        decide(ADMIN, id, "approve", 99).andExpect(status().isConflict());
        decide(ADMIN, id, "approve", 1).andExpect(status().isNoContent());

        as(STRANGER, get("/events/{id}", id)).andExpect(status().isOk());
    }

    @Test
    void aRejectedEventCannotGetPastTheAdminByBeingEdited() throws Exception {
        long id = create(SPAM);
        awaitQueued(id);
        decide(ADMIN, id, "reject", 1).andExpect(status().isNoContent());
        as(ORGANIZER, get("/events/{id}", id))
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectionReason").value("Not allowed here"));

        edit(id, "Perfectly innocent now", 10);

        as(ADMIN, get("/admin/events/review"))
                .andExpect(jsonPath("$[?(@.id == %d)].reason", id).value("Changed after being rejected"));
        as(STRANGER, get("/events/{id}", id)).andExpect(status().isNotFound());
    }

    @Test
    void checksAPublishedEventAgainWhenItsContentChangesButNotItsCapacity() throws Exception {
        long id = create("A walk in the park");
        awaitStatus(id, "PUBLISHED");

        edit(id, "A walk in the park", 25);
        assertThat(column(id, "revision")).isEqualTo("1");

        edit(id, SPAM, 25);
        awaitQueued(id);
        as(STRANGER, get("/events/{id}", id)).andExpect(status().isNotFound());
    }

    @Test
    void checksAPublishedEventAgainWhenItsTicketLinkChanges() throws Exception {
        long id = create("A walk in the park");
        awaitStatus(id, "PUBLISHED");

        String linked = json("A walk in the park", 10)
                .replaceFirst("\\{", "{\"ticketUrl\":\"https://" + SPAM + ".example.com\",");
        as(ORGANIZER, put("/events/{id}", id).contentType(MediaType.APPLICATION_JSON).content(linked))
                .andExpect(status().isOk());

        awaitQueued(id);
        as(STRANGER, get("/events/{id}", id)).andExpect(status().isNotFound());
        as(ADMIN, get("/admin/events/review"))
                .andExpect(jsonPath("$[?(@.id == %d)].ticketUrl", id).value("https://" + SPAM + ".example.com"));
    }

    private final Instant startsAt = Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);

    private String json(String description, int capacity) {
        return """
                {"title":"%s","description":"%s","category":"OTHER","startsAt":"%s","endsAt":"%s",
                 "locationName":"Town hall","city":"%s","capacity":%d}
                """.formatted(PREFIX, description, startsAt, startsAt.plus(2, ChronoUnit.HOURS), CITY, capacity);
    }

    private long create(String description) throws Exception {
        String body = as(ORGANIZER, post("/events").contentType(MediaType.APPLICATION_JSON)
                .content(json(description, 10)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private void edit(long id, String description, int capacity) throws Exception {
        as(ORGANIZER, put("/events/{id}", id).contentType(MediaType.APPLICATION_JSON)
                .content(json(description, capacity))).andExpect(status().isOk());
    }

    private ResultActions decide(long userId, long id, String decision, int revision) throws Exception {
        return as(userId, post("/admin/events/{id}/" + decision, id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"revision\":%d,\"reason\":\"Not allowed here\"}".formatted(revision)));
    }

    private ResultActions as(long userId, MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, tokens.bearer(userId)));
    }

    private String column(long id, String name) {
        return jdbc.queryForObject("SELECT " + name + "::text FROM events WHERE id = ?", String.class, id);
    }

    private void awaitStatus(long id, String expected) {
        await().atMost(WAIT).untilAsserted(() -> assertThat(column(id, "status")).isEqualTo(expected));
    }

    private void awaitQueued(long id) {
        await().atMost(WAIT).untilAsserted(() -> assertThat(column(id, "flagged_at")).isNotNull());
    }
}
