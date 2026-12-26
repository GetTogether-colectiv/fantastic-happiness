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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class EventFilterTests {

    private static final long USER_ID = 1L;
    private static final String CLUJ = "46.7712";
    private static final String CLUJ_LONGITUDE = "23.6236";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestJwtTokens tokens;

    @Autowired
    private JdbcTemplate jdbc;

    private final String tag = "filter-" + UUID.randomUUID();
    private final Instant now = Instant.now();

    @BeforeEach
    void createEvents() {
        //     title    category   starts city          lat      lon      capacity going
        insert("near", "MUSIC", 24, "Cluj-Napoca", 46.7712, 23.6236, 10, 3);
        insert("mid", "TECH", 48, "Turda", 46.5667, 23.7833, 4, 4);
        insert("far", "FOOD", 72, "Bucharest", 44.4268, 26.1025, null, 9);
        insert("unplaced", "MUSIC", 96, "Online", null, null, 20, 1);
    }

    @AfterEach
    void removeEvents() {
        jdbc.update("DELETE FROM events WHERE title LIKE ?", tag + "%");
    }

    @Test
    void everyFilterCanBeCombinedWithSearch() throws Exception {
        search().param("categories", "MUSIC", "TECH").param("hasFreeSpots", "true")
                .andExpect(jsonPath("$.content[*].title", titles("near", "unplaced")));
        search().param("categories", "MUSIC").param("city", "cluj-napoca")
                .andExpect(jsonPath("$.content[*].title", titles("near")));
        search().param("latitude", CLUJ).param("longitude", CLUJ_LONGITUDE).param("radiusKm", "50")
                .param("hasFreeSpots", "true")
                .andExpect(jsonPath("$.content[*].title", titles("near")));
        search().param("when", "PAST").andExpect(jsonPath("$.content", hasSize(0)));
        search().param("when", "ALL").param("categories", "FOOD")
                .andExpect(jsonPath("$.content[*].title", titles("far")));
        search().param("from", now.plus(60, ChronoUnit.HOURS).toString())
                .param("to", now.plus(80, ChronoUnit.HOURS).toString())
                .andExpect(jsonPath("$.content[*].title", titles("far")));
    }

    @Test
    void sortsInBothDirectionsWithEventsWithoutAValueLast() throws Exception {
        sorted("STARTS_AT", "DESC").andExpect(jsonPath("$.content[*].title", titles("unplaced", "far", "mid", "near")));
        sorted("PARTICIPANTS", "DESC").andExpect(jsonPath("$.content[*].title", titles("far", "mid", "near", "unplaced")));
        sorted("PARTICIPANTS", "ASC").andExpect(jsonPath("$.content[*].title", titles("unplaced", "near", "mid", "far")));
        sorted("FILL_RATE", "DESC").andExpect(jsonPath("$.content[*].title", titles("mid", "near", "unplaced", "far")));
        sorted("FILL_RATE", "ASC").andExpect(jsonPath("$.content[*].title", titles("unplaced", "near", "mid", "far")));
        sorted("PUBLISHED", "DESC").andExpect(status().isOk());
        sorted("DISTANCE", "ASC").param("latitude", CLUJ).param("longitude", CLUJ_LONGITUDE)
                .andExpect(jsonPath("$.content[*].title", titles("near", "mid", "far", "unplaced")));
        sorted("DISTANCE", "DESC").param("latitude", CLUJ).param("longitude", CLUJ_LONGITUDE)
                .andExpect(jsonPath("$.content[*].title", titles("far", "mid", "near", "unplaced")));
    }

    @Test
    void sortsByParticipantsUsingTheCountTheCardShows() throws Exception {
        sorted("PARTICIPANTS", "DESC")
                .andExpect(jsonPath("$.content[*].goingCount", contains(9, 4, 3, 1)));
    }

    @Test
    void eachSortHasItsOwnDefaultDirection() throws Exception {
        search().param("sort", "PARTICIPANTS").andExpect(jsonPath("$.content[0].title").value(tag + "far"));
        search().param("sort", "STARTS_AT").andExpect(jsonPath("$.content[0].title").value(tag + "near"));
    }

    @Test
    void pagesDoNotRepeatOrSkipEventsThatTie() throws Exception {
        jdbc.update("UPDATE events SET going_count = 2 WHERE title LIKE ?", tag + "%");

        for (int page = 0; page < 4; page++) {
            search().param("sort", "PARTICIPANTS").param("size", "1").param("page", "" + page)
                    .andExpect(jsonPath("$.content", hasSize(1)));
        }
        List<String> seen = new java.util.ArrayList<>();
        for (int page = 0; page < 4; page++) {
            String body = search().param("sort", "PARTICIPANTS").param("size", "1").param("page", "" + page)
                    .andReturn().getResponse().getContentAsString();
            seen.add(body.replaceAll(".*\"title\":\"" + tag + "([a-z]+)\".*", "$1"));
        }
        assertThat(seen).containsExactlyInAnyOrder("near", "mid", "far", "unplaced");
    }

    @Test
    void refusesDistanceWithoutKnowingWhereTheUserIs() throws Exception {
        search().param("radiusKm", "5").andExpect(status().isBadRequest());
        search().param("sort", "DISTANCE").andExpect(status().isBadRequest());
        search().param("latitude", CLUJ).andExpect(status().isBadRequest());
        search().param("latitude", CLUJ).param("longitude", CLUJ_LONGITUDE).param("radiusKm", "0")
                .andExpect(status().isBadRequest());
        search().param("latitude", "91").param("longitude", "0").andExpect(status().isBadRequest());
    }

    @Test
    void refusesUnknownValues() throws Exception {
        search().param("when", "SOMETIME").andExpect(status().isBadRequest());
        search().param("sort", "LUCK").andExpect(status().isBadRequest());
        search().param("direction", "SIDEWAYS").andExpect(status().isBadRequest());
        search().param("categories", "NOT_A_CATEGORY").andExpect(status().isBadRequest());
    }

    @Test
    void feedAppliesTheSameFiltersAndSorting() throws Exception {
        feed().param("categories", "MUSIC").param("sort", "PARTICIPANTS")
                .andExpect(jsonPath("$.content[*].title", titles("near", "unplaced")));
        feed().param("sort", "DISTANCE").param("latitude", CLUJ).param("longitude", CLUJ_LONGITUDE)
                .param("radiusKm", "50")
                .andExpect(jsonPath("$.content[*].title", titles("near", "mid")));
        feed().param("hasFreeSpots", "true").param("direction", "DESC")
                .andExpect(jsonPath("$.content[*].title", titles("unplaced", "far", "near")));
    }

    @Test
    void feedRefusesPastAndAllEvents() throws Exception {
        feed().param("when", "PAST").andExpect(status().isBadRequest());
        feed().param("when", "ALL").andExpect(status().isBadRequest());
        feed().param("sort", "DISTANCE").andExpect(status().isBadRequest());
    }

    @Test
    void listsEachCityOnceAlphabetically() throws Exception {
        mockMvc.perform(authorized(get("/events/cities")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasItems("Bucharest", "Cluj-Napoca", "Online", "Turda")))
                .andExpect(jsonPath("$[?(@=='Turda')]", hasSize(1)));
        List<String> cities = jdbc.queryForList("SELECT DISTINCT city FROM events WHERE city IS NOT NULL ORDER BY city",
                String.class);
        String response = mockMvc.perform(authorized(get("/events/cities"))).andReturn().getResponse()
                .getContentAsString();
        assertThat(response).isEqualTo("[" + String.join(",", cities.stream().map(c -> "\"" + c + "\"").toList()) + "]");
    }

    private ResultActionsBuilder search() {
        return new ResultActionsBuilder("/events").param("q", tag).param("size", "50");
    }

    private ResultActionsBuilder sorted(String sort, String direction) {
        return search().param("sort", sort).param("direction", direction);
    }

    private ResultActionsBuilder feed() {
        return new ResultActionsBuilder("/participation/feed").param("q", tag).param("size", "200");
    }

    private org.hamcrest.Matcher<Iterable<? extends String>> titles(String... names) {
        return contains(java.util.Arrays.stream(names).map(name -> tag + name).toArray(String[]::new));
    }

    private MockHttpServletRequestBuilder authorized(MockHttpServletRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, tokens.bearer(USER_ID));
    }

    private void insert(String title, String category, int startsInHours, String city, Double latitude,
                        Double longitude, Integer capacity, int going) {
        Instant startsAt = now.plus(startsInHours, ChronoUnit.HOURS);
        jdbc.update("""
                INSERT INTO events (title, category, starts_at, ends_at, city, location_name, latitude, longitude,
                                    capacity, going_count, organizer_id)
                VALUES (?, ?, ?, ?, ?, 'Somewhere', ?, ?, ?, ?, 1)
                """, tag + title, category, Timestamp.from(startsAt), Timestamp.from(startsAt.plus(2, ChronoUnit.HOURS)),
                city, latitude, longitude, capacity, going);
    }

    /** Collects the parameters (a later value replaces an earlier one) and performs the request when asked. */
    private final class ResultActionsBuilder {

        private final String url;
        private final java.util.Map<String, String[]> params = new java.util.LinkedHashMap<>();

        private ResultActionsBuilder(String url) {
            this.url = url;
        }

        ResultActionsBuilder param(String name, String... values) {
            params.put(name, values);
            return this;
        }

        ResultActions andExpect(org.springframework.test.web.servlet.ResultMatcher matcher) throws Exception {
            return perform().andExpect(matcher);
        }

        org.springframework.test.web.servlet.MvcResult andReturn() throws Exception {
            return perform().andReturn();
        }

        private ResultActions perform() throws Exception {
            MockHttpServletRequestBuilder request = authorized(get(url));
            params.forEach(request::param);
            return mockMvc.perform(request);
        }
    }
}
