package com.gettogether.events;

import com.gettogether.TestJwtTokens;
import com.gettogether.TestcontainersConfiguration;
import com.gettogether.users.UsersApi;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class EventSearchTests {

    private static final long DEMO_USER_ID = 1L;
    private static final String TITLE_PREFIX = "Search test ";
    private static final String ORGANIZER_NAME = "Search Test Organizer Zqxorga";
    private static final String CITY = "Cluj-Napoca";
    private static final String PAGE_SIZE = "200";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestJwtTokens tokens;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private UsersApi usersApi;

    private long organizerId;

    @BeforeEach
    void createOrganizer() {
        organizerId = jdbc.queryForObject("""
                INSERT INTO users (display_name, email, password_hash)
                VALUES (?, 'search.test.organizer@gettogether.test', 'x') RETURNING id
                """, Long.class, ORGANIZER_NAME);
    }

    @AfterEach
    void removeTestData() {
        jdbc.update("DELETE FROM events WHERE title LIKE ?", TITLE_PREFIX + "%");
        jdbc.update("DELETE FROM users WHERE id = ?", organizerId);
    }

    @Test
    void findsAnEventByAWordInItsTitle() throws Exception {
        String title = insertEvent("Zqxtitle jazz brunch", "Nothing special", "FOOD", CITY);
        insertEvent("Zqxother gathering", "Nothing special", "FOOD", CITY);

        perform(search("zqxtitle")).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].title", contains(title)));
        perform(search("jazz brunch")).andExpect(jsonPath("$.content[*].title", contains(title)));
    }

    @Test
    void findsAnEventByAWordInItsDescription() throws Exception {
        String title = insertEvent("Plain title", "Bring a blanket and a zqxdesc picnic basket", "OUTDOORS", CITY);

        perform(search("zqxdesc")).andExpect(jsonPath("$.content[*].title", contains(title)));
    }

    @Test
    void findsEventsByTheOrganizersName() throws Exception {
        String title = insertEvent("Plain title", "Nothing special", "ART", CITY);

        perform(search("zqxorga"))
                .andExpect(jsonPath("$.content[*].title", contains(title)))
                .andExpect(jsonPath("$.content[0].organizerName").value(ORGANIZER_NAME));
    }

    @Test
    void ignoresCaseAndSurroundingSpaces() throws Exception {
        String title = insertEvent("Zqxcase Concert", "Nothing special", "MUSIC", CITY);

        perform(search("  ZQXCASE  ")).andExpect(jsonPath("$.content[*].title", contains(title)));
        perform(search("zqxCASE concert")).andExpect(jsonPath("$.content[*].title", contains(title)));
        perform(search("ZQXORGA")).andExpect(jsonPath("$.content[*].title", contains(title)));
    }

    @Test
    void ignoresASearchShorterThanTwoCharacters() throws Exception {
        insertEvent("Zqxshort party", "Nothing special", "NIGHTLIFE", CITY);
        String everything = body(get("/events").param("size", PAGE_SIZE));

        assertThat(body(search("z"))).isEqualTo(everything);
        assertThat(body(search(" z "))).isEqualTo(everything);
        assertThat(body(search("   "))).isEqualTo(everything);
        assertThat(body(search("zq"))).isNotEqualTo(everything);
    }

    @Test
    void matchesPercentAndUnderscoreLiterally() throws Exception {
        String percent = insertEvent("Zqxpct 100% fun", "Nothing special", "OTHER", CITY);
        insertEvent("Zqxpct 100 fun", "Nothing special", "OTHER", CITY);
        String underscore = insertEvent("Zqxund a_b meetup", "Nothing special", "OTHER", CITY);
        insertEvent("Zqxund axb meetup", "Nothing special", "OTHER", CITY);

        perform(search("zqxpct 100%")).andExpect(jsonPath("$.content[*].title", contains(percent)));
        perform(search("a_b meetup")).andExpect(jsonPath("$.content[*].title", contains(underscore)));
        perform(search("0% fun")).andExpect(jsonPath("$.content[*].title", contains(percent)));
        perform(search("%%")).andExpect(jsonPath("$.content", empty()));
        perform(search("__")).andExpect(jsonPath("$.content", empty()));
    }

    @Test
    void matchesABackslashLiterally() throws Exception {
        String backslash = insertEvent("Zqxslash a\\b meetup", "Nothing special", "OTHER", CITY);
        insertEvent("Zqxslash ab meetup", "Nothing special", "OTHER", CITY);

        perform(search("a\\b meetup")).andExpect(jsonPath("$.content[*].title", contains(backslash)));
        perform(search("meetup \\")).andExpect(status().isOk()).andExpect(jsonPath("$.content", empty()));
    }

    @Test
    void worksTogetherWithTheOtherFilters() throws Exception {
        String tech = insertEvent("Zqxcombo talk", "Nothing special", "TECH", CITY);
        String food = insertEvent("Zqxcombo dinner", "Nothing special", "FOOD", CITY);
        String elsewhere = insertEvent("Zqxcombo hike", "Nothing special", "TECH", "Sibiu");

        perform(search("zqxcombo"))
                .andExpect(jsonPath("$.content[*].title", containsInAnyOrder(tech, food, elsewhere)));
        perform(search("zqxcombo").param("categories", "TECH"))
                .andExpect(jsonPath("$.content[*].title", containsInAnyOrder(tech, elsewhere)));
        perform(search("zqxcombo").param("categories", "TECH").param("city", "sibiu"))
                .andExpect(jsonPath("$.content[*].title", contains(elsewhere)));
    }

    @Test
    void returnsNothingWhenNothingMatches() throws Exception {
        perform(search("zqxnomatchatall")).andExpect(status().isOk())
                .andExpect(jsonPath("$.content", empty()))
                .andExpect(jsonPath("$.last").value(true));
    }

    @Test
    void showsTheOrganizerNameOnEveryListedEvent() throws Exception {
        perform(get("/events")).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].organizerName", everyItem(notNullValue())));
    }

    @Test
    void findsUserIdsByNameContaining() {
        assertThat(usersApi.findIdsByNameContaining("ZQXORGA")).containsExactly(organizerId);
        assertThat(usersApi.findIdsByNameContaining("zqxnomatchatall")).isEmpty();
        assertThat(usersApi.findIdsByNameContaining("%")).isEmpty();
        assertThat(usersApi.findIdsByNameContaining("_")).isEmpty();
        assertThat(usersApi.findIdsByNameContaining("\\")).isEmpty();
    }

    private MockHttpServletRequestBuilder search(String text) {
        return get("/events").param("size", PAGE_SIZE).param("q", text);
    }

    private ResultActions perform(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, tokens.bearer(DEMO_USER_ID)));
    }

    private String body(MockHttpServletRequestBuilder request) throws Exception {
        return perform(request).andReturn().getResponse().getContentAsString();
    }

    private String insertEvent(String titleSuffix, String description, String category, String city) {
        String title = TITLE_PREFIX + titleSuffix;
        jdbc.update("""
                INSERT INTO events (title, description, category, starts_at, ends_at, city, location_name, organizer_id)
                VALUES (?, ?, ?, now() + interval '900 days', now() + interval '900 days 2 hours', ?, 'Test venue', ?)
                """, title, description, category, city, organizerId);
        return title;
    }
}
