package com.gettogether.events;

import com.gettogether.TestJwtTokens;
import com.gettogether.TestcontainersConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.UUID;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class HideJoinedEventsTests {

    private static final long USER_ID = 1L;
    private static final long OTHER_USER_ID = 2L;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestJwtTokens tokens;

    @Autowired
    private JdbcTemplate jdbc;

    private final String tag = "joined-" + UUID.randomUUID();

    private Long goingId;

    @BeforeEach
    void createEvents() {
        goingId = insert("going", 1);
        decide(goingId, USER_ID, "GOING");
        decide(insert("skipped", 2), USER_ID, "NOT_INTERESTED");
        decide(insert("others", 3), OTHER_USER_ID, "GOING");
        insert("new", 4);
    }

    @AfterEach
    void removeEvents() {
        jdbc.update("DELETE FROM participations WHERE event_id IN (SELECT id FROM events WHERE title LIKE ?)", tag + "%");
        jdbc.update("DELETE FROM events WHERE title LIKE ?", tag + "%");
    }

    @ParameterizedTest
    @EnumSource(value = EventSort.class, names = {"STARTS_AT", "FOR_YOU"})
    void hidesOnlyTheCallersJoinedEventsByDefault(EventSort sort) throws Exception {
        find(search().param("sort", sort.name()))
                .andExpect(jsonPath("$.content[*].title", containsInAnyOrder(titles("skipped", "others", "new"))));
    }

    @ParameterizedTest
    @EnumSource(value = EventSort.class, names = {"STARTS_AT", "FOR_YOU"})
    void showsJoinedEventsWhenAsked(EventSort sort) throws Exception {
        find(search().param("sort", sort.name()).param("hideJoined", "false"))
                .andExpect(jsonPath("$.content[*].title",
                        containsInAnyOrder(titles("going", "skipped", "others", "new"))));
    }

    @Test
    void hidesJoinedEventsFromAMapArea() throws Exception {
        find(inArea(search())).andExpect(jsonPath("$.content[*].title", contains(titles("skipped", "others", "new"))));
        find(inArea(search()).param("hideJoined", "false"))
                .andExpect(jsonPath("$.content[*].title", contains(titles("going", "skipped", "others", "new"))));
    }

    @ParameterizedTest
    @EnumSource(value = EventSort.class, names = {"STARTS_AT", "FOR_YOU"})
    void pagesAreFullAndCountedWithoutTheHiddenEvents(EventSort sort) throws Exception {
        find(search().param("sort", sort.name()).param("size", "2"))
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.last").value(false));
        find(search().param("sort", sort.name()).param("size", "2").param("page", "1"))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.last").value(true));
    }

    @ParameterizedTest
    @EnumSource(value = EventSort.class, names = {"STARTS_AT", "FOR_YOU"})
    void theSwipeFeedShowsJoinedEventsOnlyWhenAskedAndNeverSkippedOnes(EventSort sort) throws Exception {
        find(get("/participation/feed").param("q", tag).param("sort", sort.name()))
                .andExpect(jsonPath("$.content[*].title", containsInAnyOrder(titles("others", "new"))))
                .andExpect(jsonPath("$.joinedIds").isEmpty());
        find(get("/participation/feed").param("q", tag).param("sort", sort.name()).param("hideJoined", "false"))
                .andExpect(jsonPath("$.content[*].title", containsInAnyOrder(titles("going", "others", "new"))))
                .andExpect(jsonPath("$.joinedIds", contains(goingId.intValue())));
    }

    private MockHttpServletRequestBuilder search() {
        return get("/events").param("q", tag);
    }

    private static MockHttpServletRequestBuilder inArea(MockHttpServletRequestBuilder request) {
        return request.param("minLatitude", "46").param("maxLatitude", "47")
                .param("minLongitude", "23").param("maxLongitude", "24");
    }

    private ResultActions find(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, tokens.bearer(USER_ID)))
                .andExpect(status().isOk());
    }

    private String[] titles(String... names) {
        return java.util.Arrays.stream(names).map(name -> tag + name).toArray(String[]::new);
    }

    private Long insert(String name, int startsInDays) {
        return jdbc.queryForObject("""
                INSERT INTO events (title, category, starts_at, ends_at, city, location_name, latitude, longitude,
                                    organizer_id)
                VALUES (?, 'TECH', now() + make_interval(days => ?), now() + make_interval(days => ?, hours => 2),
                        'Cluj-Napoca', 'Test location', 46.77, 23.59, 3)
                RETURNING id
                """, Long.class, tag + name, startsInDays, startsInDays);
    }

    private void decide(Long eventId, long userId, String status) {
        jdbc.update("INSERT INTO participations (user_id, event_id, status) VALUES (?, ?, ?)", userId, eventId, status);
    }
}
