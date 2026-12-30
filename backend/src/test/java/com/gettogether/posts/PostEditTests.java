package com.gettogether.posts;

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
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class PostEditTests {

    private static final long AUTHOR_ID = 1L;
    private static final long OTHER_USER_ID = 2L;
    private static final long UNKNOWN_POST_ID = 999_999L;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestJwtTokens tokens;

    @Autowired
    private JdbcTemplate jdbc;

    private Long eventId;
    private Long otherEventId;
    private Long postId;

    @BeforeEach
    void createEndedEventWithPost() {
        eventId = insertEndedEvent("Post edit test");
        otherEventId = insertEndedEvent("Another post edit test");
        postId = jdbc.queryForObject("""
                INSERT INTO posts (user_id, event_id, rating, text)
                VALUES (?, ?, 3, 'Fine')
                RETURNING id
                """, Long.class, AUTHOR_ID, eventId);
    }

    @AfterEach
    void removeTestData() {
        jdbc.update("DELETE FROM posts WHERE event_id IN (?, ?)", eventId, otherEventId);
        jdbc.update("DELETE FROM participations WHERE event_id IN (?, ?)", eventId, otherEventId);
        jdbc.update("DELETE FROM events WHERE id IN (?, ?)", eventId, otherEventId);
    }

    @Test
    void authorChangesRatingAndText() throws Exception {
        update(AUTHOR_ID, eventId, postId, "{\"rating\":5,\"text\":\"Better than I remembered\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(postId))
                .andExpect(jsonPath("$.rating").value(5))
                .andExpect(jsonPath("$.text").value("Better than I remembered"))
                .andExpect(jsonPath("$.authorName").value("Alexandra Pop"));

        assertThat(jdbc.queryForObject("SELECT rating FROM posts WHERE id = ?", Integer.class, postId)).isEqualTo(5);
        assertThat(jdbc.queryForObject("SELECT text FROM posts WHERE id = ?", String.class, postId))
                .isEqualTo("Better than I remembered");
    }

    @Test
    void authorCanRemoveTheTextAndKeepsTheCommentCount() throws Exception {
        jdbc.update("INSERT INTO post_comments (post_id, user_id, text) VALUES (?, ?, 'Agreed')", postId,
                OTHER_USER_ID);

        update(AUTHOR_ID, eventId, postId, "{\"rating\":4}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.text").doesNotExist())
                .andExpect(jsonPath("$.commentCount").value(1));
    }

    @Test
    void anotherUserCannotChangeThePost() throws Exception {
        update(OTHER_USER_ID, eventId, postId, "{\"rating\":1}")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("NOT_POST_AUTHOR"));

        assertThat(jdbc.queryForObject("SELECT rating FROM posts WHERE id = ?", Integer.class, postId)).isEqualTo(3);
    }

    @Test
    void validatesRatingAndText() throws Exception {
        List<String> invalidBodies = List.of(
                "{}",
                "{\"rating\":0}",
                "{\"rating\":6}",
                "{\"rating\":3,\"text\":\"" + "x".repeat(1001) + "\"}");

        for (String body : invalidBodies) {
            update(AUTHOR_ID, eventId, postId, body).andExpect(status().isBadRequest());
        }
        assertThat(jdbc.queryForObject("SELECT rating FROM posts WHERE id = ?", Integer.class, postId)).isEqualTo(3);
    }

    @Test
    void returnsNotFoundForAnUnknownPostOrAnotherEvent() throws Exception {
        update(AUTHOR_ID, eventId, UNKNOWN_POST_ID, "{\"rating\":4}").andExpect(status().isNotFound());
        update(AUTHOR_ID, otherEventId, postId, "{\"rating\":4}").andExpect(status().isNotFound());
        remove(AUTHOR_ID, otherEventId, postId).andExpect(status().isNotFound());
        assertThat(postCount()).isEqualTo(1);
    }

    @Test
    void authorDeletesThePostWithItsCommentsAndPhotos() throws Exception {
        jdbc.update("INSERT INTO post_comments (post_id, user_id, text) VALUES (?, ?, 'Agreed')", postId,
                OTHER_USER_ID);
        jdbc.update("INSERT INTO post_photos (post_id, file_name, position) VALUES (?, 'test.jpg', 0)", postId);

        remove(AUTHOR_ID, eventId, postId).andExpect(status().isNoContent());

        assertThat(postCount()).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM post_comments WHERE post_id = ?", Integer.class, postId))
                .isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM post_photos WHERE post_id = ?", Integer.class, postId))
                .isZero();
    }

    @Test
    void anotherUserCannotDeleteThePost() throws Exception {
        remove(OTHER_USER_ID, eventId, postId)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("NOT_POST_AUTHOR"));

        assertThat(postCount()).isEqualTo(1);
    }

    @Test
    void anAuthorCanReviewAgainAfterDeleting() throws Exception {
        jdbc.update("INSERT INTO participations (user_id, event_id, status) VALUES (?, ?, 'GOING')", AUTHOR_ID,
                eventId);
        remove(AUTHOR_ID, eventId, postId).andExpect(status().isNoContent());

        mockMvc.perform(post("/events/{eventId}/posts", eventId)
                        .header(HttpHeaders.AUTHORIZATION, tokens.bearer(AUTHOR_ID))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"rating\":2}"))
                .andExpect(status().isCreated());
    }

    @Test
    void requiresSignIn() throws Exception {
        mockMvc.perform(put("/events/{eventId}/posts/{postId}", eventId, postId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"rating\":4}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/events/{eventId}/posts/{postId}", eventId, postId))
                .andExpect(status().isUnauthorized());
    }

    private Long insertEndedEvent(String title) {
        return jdbc.queryForObject("""
                INSERT INTO events (title, category, starts_at, ends_at, city, location_name, organizer_id)
                VALUES (?, 'OTHER', now() - interval '2 days', now() - interval '1 day',
                        'Cluj-Napoca', 'Test location', ?)
                RETURNING id
                """, Long.class, title, AUTHOR_ID);
    }

    private ResultActions update(long userId, long targetEventId, long targetPostId, String body) throws Exception {
        return mockMvc.perform(put("/events/{eventId}/posts/{postId}", targetEventId, targetPostId)
                .header(HttpHeaders.AUTHORIZATION, tokens.bearer(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private ResultActions remove(long userId, long targetEventId, long targetPostId) throws Exception {
        return mockMvc.perform(delete("/events/{eventId}/posts/{postId}", targetEventId, targetPostId)
                .header(HttpHeaders.AUTHORIZATION, tokens.bearer(userId)));
    }

    private int postCount() {
        return jdbc.queryForObject("SELECT count(*) FROM posts WHERE id = ?", Integer.class, postId);
    }
}
