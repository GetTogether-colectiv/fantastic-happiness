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
class DiscoverSortTests {

    private static final String CITY = "Sortville";
    private static final String CROWDED_CITY = "Crowdville";
    private static final long ORGANIZER_ID = 1L;
    private static final String PASSWORD_HASH = "$2y$10$8RwEChWvA32vO5ycMdKDD.otPCR1PZ0LejeGqsh/nwRArp3GZvan.";
    private static final int CROWD = 205;
    private static final int PAGE_SIZE = 200;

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
        Instant firstStart = Instant.now().plus(10, ChronoUnit.DAYS);
        plain = createEvent(EventCategory.FOOD, firstStart);
        music = createEvent(EventCategory.MUSIC, firstStart.plus(1, ChronoUnit.HOURS));
        sports = createEvent(EventCategory.SPORTS, firstStart.plus(2, ChronoUnit.HOURS));
        tech = createEvent(EventCategory.TECH, firstStart.plus(3, ChronoUnit.HOURS));
    }

    @Test
    void forYouRanksByTheUsersPreferencesAndTagsTheMatchingEvents() throws Exception {
        preferCategories(EventCategory.SPORTS);

        ResultActions response = perform(forYou());

        expectIds(response, sports, plain, music, tech);
        expectForYou(response, true, false, false, false);
    }

    @Test
    void theDefaultSortStaysByStartTimeWhateverTheUserPrefers() throws Exception {
        preferCategories(EventCategory.SPORTS);
        befriend(viewer, friend);
        participationApi.setStatus(friend, tech, ParticipationStatus.GOING);

        ResultActions response = perform(discover());

        expectIds(response, plain, music, sports, tech);
        expectForYou(response, false, false, false, false);
    }

    @Test
    void startsAtGivesTheStartTimeOrderWhateverTheUserPrefers() throws Exception {
        preferCategories(EventCategory.SPORTS);
        befriend(viewer, friend);
        participationApi.setStatus(friend, tech, ParticipationStatus.GOING);

        ResultActions response = perform(discover().param("sort", "STARTS_AT"));

        expectIds(response, plain, music, sports, tech);
        expectForYou(response, false, false, false, false);
    }

    @Test
    void forYouKeepsTheStartTimeOrderWhenNothingSuitsTheUser() throws Exception {
        ResultActions response = perform(forYou());

        expectIds(response, plain, music, sports, tech);
        expectForYou(response, false, false, false, false);
    }

    @Test
    void changingThePreferredCategoriesChangesTheOrder() throws Exception {
        preferCategories(EventCategory.SPORTS);
        expectIds(perform(forYou()), sports, plain, music, tech);

        preferCategories(EventCategory.TECH);
        expectIds(perform(forYou()), tech, plain, music, sports);

        preferCategories(EventCategory.MUSIC, EventCategory.TECH);
        expectIds(perform(forYou()), music, tech, plain, sports);
    }

    @Test
    void movesEventsWithFriendsGoingUp() throws Exception {
        befriend(viewer, friend);
        participationApi.setStatus(friend, tech, ParticipationStatus.GOING);

        ResultActions response = perform(forYou());

        expectIds(response, tech, plain, music, sports);
        expectForYou(response, false, false, false, false);
    }

    @Test
    void forYouIgnoresTheDirection() throws Exception {
        preferCategories(EventCategory.SPORTS);

        expectIds(perform(forYou().param("direction", "ASC")), sports, plain, music, tech);
        expectIds(perform(forYou().param("direction", "DESC")), sports, plain, music, tech);
    }

    @Test
    void pagesTheRankedList() throws Exception {
        preferCategories(EventCategory.TECH);

        ResultActions first = perform(forYou().param("size", "2"));
        expectIds(first, tech, plain);
        first.andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.last").value(false));

        ResultActions second = perform(forYou().param("size", "2").param("page", "1"));
        expectIds(second, music, sports);
        second.andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.last").value(true));

        perform(forYou().param("size", "2").param("page", "7"))
                .andExpect(jsonPath("$.content", hasSize(0)))
                .andExpect(jsonPath("$.last").value(true));
    }

    @Test
    void startsAtPagesInTheDatabase() throws Exception {
        preferCategories(EventCategory.TECH);

        ResultActions second = perform(discover().param("sort", "STARTS_AT").param("size", "2").param("page", "1"));

        expectIds(second, sports, tech);
        second.andExpect(jsonPath("$.page").value(1)).andExpect(jsonPath("$.last").value(true));
    }

    @Test
    void forYouKeepsTheOtherFiltersWorking() throws Exception {
        preferCategories(EventCategory.SPORTS);

        expectIds(perform(forYou().param("categories", "TECH")), tech);
        expectIds(perform(forYou().param("q", "discover sort test")), sports, plain, music, tech);
        expectIds(perform(forYou().param("q", "nomatchzqx")));
    }

    @Test
    void forYouRanksPastTwoHundredMatchesAndReachesTheLastPage() throws Exception {
        jdbc.update("""
                INSERT INTO events (title, category, starts_at, ends_at, city, location_name, capacity, organizer_id)
                SELECT 'Discover crowd test', CASE WHEN n = ? THEN 'SPORTS' ELSE 'OTHER' END,
                       now() + interval '20 days' + n * interval '1 minute',
                       now() + interval '20 days 2 hours' + n * interval '1 minute',
                       ?, 'Test location', 100, ?
                FROM generate_series(1, ?) AS n
                """, CROWD, CROWDED_CITY, ORGANIZER_ID, CROWD);
        Long lastByStartTime = jdbc.queryForObject("""
                SELECT id FROM events WHERE title = 'Discover crowd test' AND category = 'SPORTS'
                """, Long.class);
        preferCategories(EventCategory.SPORTS);

        perform(crowd().param("sort", "FOR_YOU").param("size", String.valueOf(PAGE_SIZE)))
                .andExpect(jsonPath("$.content", hasSize(PAGE_SIZE)))
                .andExpect(jsonPath("$.content[0].id").value(lastByStartTime))
                .andExpect(jsonPath("$.content[0].forYou").value(true))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.last").value(false));
        perform(crowd().param("sort", "FOR_YOU").param("size", String.valueOf(PAGE_SIZE)).param("page", "1"))
                .andExpect(jsonPath("$.content", hasSize(CROWD - PAGE_SIZE)))
                .andExpect(jsonPath("$.last").value(true));
    }

    private MockHttpServletRequestBuilder discover() {
        return get("/events").param("city", CITY);
    }

    private MockHttpServletRequestBuilder forYou() {
        return discover().param("sort", "FOR_YOU");
    }

    private MockHttpServletRequestBuilder crowd() {
        return get("/events").param("city", CROWDED_CITY);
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
                VALUES (?, gen_random_uuid() || '@discover-sort.test', ?)
                RETURNING id
                """, Long.class, "Sorttest " + name, PASSWORD_HASH);
    }

    private void befriend(Long requesterId, Long addresseeId) {
        jdbc.update("INSERT INTO friendships (requester_id, addressee_id, status) VALUES (?, ?, 'ACCEPTED')",
                requesterId, addresseeId);
    }

    private Long createEvent(EventCategory category, Instant startsAt) {
        return jdbc.queryForObject("""
                INSERT INTO events (title, category, starts_at, ends_at, city, location_name, capacity, organizer_id)
                VALUES ('Discover sort test', ?, ?, ?, ?, 'Test location', 100, ?)
                RETURNING id
                """, Long.class, category.name(), Timestamp.from(startsAt),
                Timestamp.from(startsAt.plus(1, ChronoUnit.HOURS)), CITY, ORGANIZER_ID);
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
