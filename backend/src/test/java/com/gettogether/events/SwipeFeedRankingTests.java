package com.gettogether.events;

import com.gettogether.TestJwtTokens;
import com.gettogether.TestcontainersConfiguration;
import com.gettogether.participation.ParticipationApi;
import com.gettogether.participation.ParticipationStatus;
import com.gettogether.shared.EventCategory;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class SwipeFeedRankingTests {

    private static final String FEED_URL = "/participation/feed";
    private static final long ORGANIZER_ID = 1L;
    private static final String PASSWORD_HASH = "$2y$10$8RwEChWvA32vO5ycMdKDD.otPCR1PZ0LejeGqsh/nwRArp3GZvan.";
    private static final int FEED_SIZE = 10;
    private static final int CROWD = 105;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestJwtTokens tokens;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ParticipationApi participationApi;

    private Long viewer;
    private Long friend;
    private Long plain;
    private Long music;
    private Long sports;
    private Long tech;

    @BeforeEach
    void createViewerAndEvents() {
        viewer = createUser("Viewer");
        friend = createUser("Friend");
        jdbc.update("""
                INSERT INTO participations (user_id, event_id, status)
                SELECT CAST(? AS BIGINT), id, 'NOT_INTERESTED' FROM events
                """, viewer);
        jdbc.update("UPDATE participations SET created_at = now() - interval '61 days' WHERE user_id = ?", viewer);
        Instant firstStart = Instant.now().plus(10, ChronoUnit.DAYS);
        plain = createEvent(EventCategory.FOOD, firstStart);
        music = createEvent(EventCategory.MUSIC, firstStart.plus(1, ChronoUnit.HOURS));
        sports = createEvent(EventCategory.SPORTS, firstStart.plus(2, ChronoUnit.HOURS));
        tech = createEvent(EventCategory.TECH, firstStart.plus(3, ChronoUnit.HOURS));
    }

    @Test
    void keepsTheStartTimeOrderWhenNothingSuitsTheUser() throws Exception {
        ResultActions response = feed(FEED_SIZE);

        expectIds(response, plain, music, sports, tech);
        expectForYou(response, false, false, false, false);
    }

    @Test
    void theDefaultSortIgnoresThePreferences() throws Exception {
        preferCategories(EventCategory.SPORTS);

        ResultActions response = defaultFeed(FEED_SIZE);

        expectIds(response, plain, music, sports, tech);
        expectForYou(response, false, false, false, false);
    }

    @Test
    void movesEventsInThePreferredCategoriesToTheTopAndTagsThem() throws Exception {
        preferCategories(EventCategory.SPORTS);

        ResultActions response = feed(FEED_SIZE);

        expectIds(response, sports, plain, music, tech);
        expectForYou(response, true, false, false, false);
    }

    @Test
    void changingThePreferredCategoriesChangesTheOrder() throws Exception {
        preferCategories(EventCategory.SPORTS);
        expectIds(feed(FEED_SIZE), sports, plain, music, tech);

        preferCategories(EventCategory.TECH);
        ResultActions techFirst = feed(FEED_SIZE);
        expectIds(techFirst, tech, plain, music, sports);
        expectForYou(techFirst, true, false, false, false);

        preferCategories(EventCategory.MUSIC, EventCategory.TECH);
        ResultActions twoCategories = feed(FEED_SIZE);
        expectIds(twoCategories, music, tech, plain, sports);
        expectForYou(twoCategories, true, true, false, false);
    }

    @Test
    void movesEventsWithFriendsGoingUpWithoutTaggingThemForYou() throws Exception {
        befriend(viewer, friend, "ACCEPTED");
        participationApi.setStatus(friend, tech, ParticipationStatus.GOING);

        ResultActions response = feed(FEED_SIZE);

        expectIds(response, tech, plain, music, sports);
        expectForYou(response, false, false, false, false);
        response.andExpect(jsonPath("$.content[0].goingCount").value(1));
    }

    @Test
    void reportsHowManySimilarUsersAreGoing() throws Exception {
        Long firstSimilarUser = createUser("Similar one");
        Long secondSimilarUser = createUser("Similar two");
        Long sharedFirst = createEvent(EventCategory.OTHER, Instant.now().plus(30, ChronoUnit.DAYS));
        Long sharedSecond = createEvent(EventCategory.OTHER, Instant.now().plus(31, ChronoUnit.DAYS));
        for (Long userId : List.of(viewer, firstSimilarUser, secondSimilarUser)) {
            participationApi.setStatus(userId, sharedFirst, ParticipationStatus.GOING);
            participationApi.setStatus(userId, sharedSecond, ParticipationStatus.GOING);
        }
        participationApi.setStatus(firstSimilarUser, tech, ParticipationStatus.GOING);
        participationApi.setStatus(secondSimilarUser, tech, ParticipationStatus.GOING);

        ResultActions response = feed(FEED_SIZE);

        expectIds(response, tech, plain, music, sports);
        response.andExpect(jsonPath("$.content[0].similarUsersGoing").value(2));
        response.andExpect(jsonPath("$.content[1].similarUsersGoing").value(0));
    }

    @Test
    void ignoresPendingFriendshipsAndPeopleWhoAreNotFriends() throws Exception {
        Long requested = createUser("Requested");
        Long stranger = createUser("Stranger");
        befriend(viewer, requested, "PENDING");
        participationApi.setStatus(requested, music, ParticipationStatus.GOING);
        participationApi.setStatus(stranger, tech, ParticipationStatus.GOING);

        expectIds(feed(FEED_SIZE), plain, music, sports, tech);
    }

    @Test
    void ignoresFriendsWhoAreNotGoing() throws Exception {
        befriend(viewer, friend, "ACCEPTED");
        participationApi.setStatus(friend, tech, ParticipationStatus.NOT_INTERESTED);

        expectIds(feed(FEED_SIZE), plain, music, sports, tech);
    }

    @Test
    void weighsCategoriesAboveFriendsAboveEventsStartingSoon() throws Exception {
        Long soon = createEvent(EventCategory.OTHER, Instant.now().plus(1, ChronoUnit.DAYS));
        preferCategories(EventCategory.SPORTS);
        befriend(viewer, friend, "ACCEPTED");
        participationApi.setStatus(friend, tech, ParticipationStatus.GOING);

        ResultActions response = feed(FEED_SIZE);

        expectIds(response, sports, tech, soon, plain, music);
        expectForYou(response, true, false, false, false, false);
    }

    @Test
    void rankingHappensBeforeTheSizeLimit() throws Exception {
        preferCategories(EventCategory.TECH);

        expectIds(feed(1), tech);
        expectIds(feed(2), tech, plain);
    }

    @Test
    void ranksEveryEventNotJustTheFirstHundred() throws Exception {
        jdbc.update("""
                INSERT INTO events (title, category, starts_at, ends_at, city, location_name, capacity, organizer_id)
                SELECT 'Swipe ranking crowd', CASE WHEN n = ? THEN 'SPORTS' ELSE 'OTHER' END,
                       now() + interval '20 days' + n * interval '1 minute',
                       now() + interval '20 days 2 hours' + n * interval '1 minute',
                       'Cluj-Napoca', 'Test location', 100, ?
                FROM generate_series(1, ?) AS n
                """, CROWD, ORGANIZER_ID, CROWD);
        Long lastByStartTime = jdbc.queryForObject("""
                SELECT id FROM events WHERE title = 'Swipe ranking crowd' AND category = 'SPORTS'
                """, Long.class);
        preferCategories(EventCategory.SPORTS);

        ResultActions response = feed(2);

        expectIds(response, sports, lastByStartTime);
        expectForYou(response, true, true);
    }

    @Test
    void neverBringsBackEventsTheUserAlreadySwiped() throws Exception {
        preferCategories(EventCategory.SPORTS, EventCategory.TECH);
        participationApi.setStatus(viewer, sports, ParticipationStatus.NOT_INTERESTED);
        participationApi.setStatus(viewer, tech, ParticipationStatus.GOING);

        expectIds(feed(FEED_SIZE), plain, music);
    }

    private ResultActions feed(int size) throws Exception {
        return perform(get(FEED_URL).param("size", String.valueOf(size)).param("sort", "FOR_YOU"));
    }

    private ResultActions defaultFeed(int size) throws Exception {
        return perform(get(FEED_URL).param("size", String.valueOf(size)));
    }

    private ResultActions perform(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, tokens.bearer(viewer)))
                .andExpect(status().isOk());
    }

    private void preferCategories(EventCategory... categories) throws Exception {
        String body = Arrays.stream(categories)
                .map(category -> "\"" + category.name() + "\"")
                .collect(Collectors.joining(",", "{\"categories\":[", "]}"));
        mockMvc.perform(put("/users/me/preferences").header(HttpHeaders.AUTHORIZATION, tokens.bearer(viewer))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
    }

    private Long createUser(String name) {
        return jdbc.queryForObject("""
                INSERT INTO users (display_name, email, password_hash)
                VALUES (?, gen_random_uuid() || '@swipe-ranking.test', ?)
                RETURNING id
                """, Long.class, "Rankingtest " + name, PASSWORD_HASH);
    }

    private void befriend(Long requesterId, Long addresseeId, String status) {
        jdbc.update("INSERT INTO friendships (requester_id, addressee_id, status) VALUES (?, ?, ?)",
                requesterId, addresseeId, status);
    }

    private Long createEvent(EventCategory category, Instant startsAt) {
        return jdbc.queryForObject("""
                INSERT INTO events (title, category, starts_at, ends_at, city, location_name, capacity, organizer_id)
                VALUES ('Swipe ranking test', ?, ?, ?, 'Cluj-Napoca', 'Test location', 100, ?)
                RETURNING id
                """, Long.class, category.name(), Timestamp.from(startsAt),
                Timestamp.from(startsAt.plus(1, ChronoUnit.HOURS)), ORGANIZER_ID);
    }

    private void expectIds(ResultActions response, Long... ids) throws Exception {
        response.andExpect(jsonPath("$.content", hasSize(ids.length)));
        for (int index = 0; index < ids.length; index++) {
            response.andExpect(jsonPath("$.content[" + index + "].id").value(ids[index]));
        }
    }

    private void expectForYou(ResultActions response, boolean... flags) throws Exception {
        for (int index = 0; index < flags.length; index++) {
            response.andExpect(jsonPath("$.content[" + index + "].forYou").value(flags[index]));
        }
    }
}
