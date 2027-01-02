package com.gettogether.events;

import com.gettogether.TestJwtTokens;
import com.gettogether.TestcontainersConfiguration;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.hamcrest.Matchers.nullValue;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@RecordApplicationEvents
class EventManagementTests {

    private static final String TEST_TITLE_PREFIX = "Management test";
    private static final long ORGANIZER = 1L;
    private static final long OTHER_USER = 2L;
    private static final long UNKNOWN_EVENT_ID = 999_999L;
    private static final double LATITUDE = 46.77;
    private static final double LONGITUDE = 23.59;
    private static final double NEW_LATITUDE = 46.7712;
    private static final double NEW_LONGITUDE = 23.6236;
    private static final String NO_COORDINATE = "null";
    private static final int CAPACITY = 30;
    private static final String TICKET_URL = "https://www.eventim.ro/event/7?lang=ro";
    private static final String NEW_TICKET_URL = "http://www.iabilet.ro/bilete-concert";
    private static final int TICKET_URL_MAX_LENGTH = 500;
    private static final long EVENT_LENGTH_HOURS = 2;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestJwtTokens tokens;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ApplicationEvents applicationEvents;

    @AfterEach
    void removeTestEvents() {
        jdbc.update("DELETE FROM events WHERE title LIKE ?", TEST_TITLE_PREFIX + "%");
    }

    @Test
    void createsAnEventOrganizedByTheCurrentUserThatAppearsInTheList() throws Exception {
        Instant startsAt = Instant.parse("2998-06-01T10:00:00Z");
        String title = TEST_TITLE_PREFIX + " create";

        create(OTHER_USER, eventJson(title, startsAt, startsAt.plus(EVENT_LENGTH_HOURS, ChronoUnit.HOURS),
                String.valueOf(CAPACITY)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.title").value(title))
                .andExpect(jsonPath("$.organizerId").value(OTHER_USER))
                .andExpect(jsonPath("$.capacity").value(CAPACITY))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.status").value("PENDING"));

        jdbc.update("UPDATE events SET status = 'PUBLISHED' WHERE title = ?", title);
        mockMvc.perform(get("/events").header(HttpHeaders.AUTHORIZATION, tokens.bearer(ORGANIZER))
                        .param("from", startsAt.toString()).param("to", startsAt.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value(title));
    }

    @Test
    void allowsAnEventWithoutACapacityLimit() throws Exception {
        create(OTHER_USER, validJson(TEST_TITLE_PREFIX + " unlimited", "null"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.capacity").value(nullValue()));
    }

    @Test
    void ignoresAnOrganizerSentInTheBody() throws Exception {
        String json = validJson(TEST_TITLE_PREFIX + " organizer", "10").replace("{", "{ \"organizerId\": 3,");

        create(OTHER_USER, json)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.organizerId").value(OTHER_USER));
    }

    @Test
    void requiresACurrentUser() throws Exception {
        mockMvc.perform(post("/events").contentType(MediaType.APPLICATION_JSON)
                        .content(validJson(TEST_TITLE_PREFIX + " anonymous", "10")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsABlankTitle() throws Exception {
        Instant startsAt = Instant.now().plus(1, ChronoUnit.DAYS);

        create(OTHER_USER, eventJson(" ", startsAt, startsAt.plus(EVENT_LENGTH_HOURS, ChronoUnit.HOURS), "10"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.title").value("Title is required"));
    }

    @Test
    void rejectsAStartInThePast() throws Exception {
        Instant startsAt = Instant.now().minus(1, ChronoUnit.DAYS);

        create(OTHER_USER, eventJson(TEST_TITLE_PREFIX + " past", startsAt,
                startsAt.plus(EVENT_LENGTH_HOURS, ChronoUnit.HOURS), "10"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.startsAt").value("Start can't be in the past"));
    }

    @Test
    void rejectsAnEndThatIsNotAfterTheStart() throws Exception {
        Instant startsAt = Instant.now().plus(1, ChronoUnit.DAYS);

        create(OTHER_USER, eventJson(TEST_TITLE_PREFIX + " same", startsAt, startsAt, "10"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.endsAt").value("End must be after start"));
        create(OTHER_USER, eventJson(TEST_TITLE_PREFIX + " before", startsAt,
                startsAt.minus(1, ChronoUnit.HOURS), "10"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.endsAt").value("End must be after start"));
    }

    @Test
    void rejectsANonPositiveCapacity() throws Exception {
        create(OTHER_USER, validJson(TEST_TITLE_PREFIX + " capacity", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.capacity").value("Capacity must be a positive number"));
    }

    @Test
    void rejectsMissingRequiredFields() throws Exception {
        create(OTHER_USER, "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.title").exists())
                .andExpect(jsonPath("$.fieldErrors.category").exists())
                .andExpect(jsonPath("$.fieldErrors.startsAt").exists())
                .andExpect(jsonPath("$.fieldErrors.endsAt").exists())
                .andExpect(jsonPath("$.fieldErrors.locationName").exists())
                .andExpect(jsonPath("$.fieldErrors.city").exists());
    }

    @Test
    void submitsANewEventForChecking() throws Exception {
        MvcResult result = create(OTHER_USER, validJson(TEST_TITLE_PREFIX + " published", "10"))
                .andExpect(status().isCreated())
                .andReturn();
        Number id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");

        assertThat(applicationEvents.stream(EventSubmitted.class)).singleElement().satisfies(event -> {
            assertThat(event.eventId()).isEqualTo(id.longValue());
            assertThat(event.revision()).isEqualTo(1);
        });
        assertThat(applicationEvents.stream(EventPublished.class)).isEmpty();
    }

    @Test
    void savesTheMapPositionOfANewEvent() throws Exception {
        MvcResult result = create(OTHER_USER, validJson(TEST_TITLE_PREFIX + " located", "10",
                String.valueOf(LATITUDE), String.valueOf(LONGITUDE)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.latitude").value(LATITUDE))
                .andExpect(jsonPath("$.longitude").value(LONGITUDE))
                .andReturn();
        Number id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");

        // Read by its creator: nobody else sees it before it is published.
        mockMvc.perform(get("/events/{id}", id).header(HttpHeaders.AUTHORIZATION, tokens.bearer(OTHER_USER)))
                .andExpect(jsonPath("$.latitude").value(LATITUDE))
                .andExpect(jsonPath("$.longitude").value(LONGITUDE));
    }

    @Test
    void allowsAnEventWithoutAMapPosition() throws Exception {
        create(OTHER_USER, validJson(TEST_TITLE_PREFIX + " no location", "10"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.latitude").value(nullValue()))
                .andExpect(jsonPath("$.longitude").value(nullValue()));
    }

    @Test
    void rejectsALatitudeOutOfRange() throws Exception {
        create(OTHER_USER, validJson(TEST_TITLE_PREFIX + " far north", "10", "91", String.valueOf(LONGITUDE)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.latitude").value("Latitude must be between -90 and 90"));
    }

    @Test
    void rejectsALongitudeOutOfRange() throws Exception {
        create(OTHER_USER, validJson(TEST_TITLE_PREFIX + " far east", "10", String.valueOf(LATITUDE), "181"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.longitude").value("Longitude must be between -180 and 180"));
    }

    @Test
    void rejectsALatitudeWithoutALongitude() throws Exception {
        create(OTHER_USER, validJson(TEST_TITLE_PREFIX + " half location", "10",
                String.valueOf(LATITUDE), NO_COORDINATE))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.latitude").value("Latitude and longitude must be given together"));
    }

    @Test
    void letsTheOrganizerEditTheEventAndItsMapPosition() throws Exception {
        Long eventId = insertEvent();
        String title = TEST_TITLE_PREFIX + " edited";

        edit(eventId, ORGANIZER, validJson(title, "10", String.valueOf(NEW_LATITUDE), String.valueOf(NEW_LONGITUDE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(eventId))
                .andExpect(jsonPath("$.title").value(title))
                .andExpect(jsonPath("$.capacity").value(10))
                .andExpect(jsonPath("$.latitude").value(NEW_LATITUDE))
                .andExpect(jsonPath("$.longitude").value(NEW_LONGITUDE));

        assertThat(jdbc.queryForObject("SELECT title FROM events WHERE id = ?", String.class, eventId))
                .isEqualTo(title);
        assertThat(jdbc.queryForObject("SELECT latitude FROM events WHERE id = ?", Double.class, eventId))
                .isEqualTo(NEW_LATITUDE);
        assertThat(jdbc.queryForObject("SELECT longitude FROM events WHERE id = ?", Double.class, eventId))
                .isEqualTo(NEW_LONGITUDE);
    }

    @Test
    void forbidsEditingAnotherUsersEvent() throws Exception {
        Long eventId = insertEvent();

        edit(eventId, OTHER_USER, validJson(TEST_TITLE_PREFIX + " hijacked", "10"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        assertThat(jdbc.queryForObject("SELECT title FROM events WHERE id = ?", String.class, eventId))
                .isEqualTo(TEST_TITLE_PREFIX + " seed");
    }

    @Test
    void returnsNotFoundWhenEditingAnUnknownEvent() throws Exception {
        edit(UNKNOWN_EVENT_ID, ORGANIZER, validJson(TEST_TITLE_PREFIX + " unknown", "10"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void rejectsInvalidDataWhenEditing() throws Exception {
        Long eventId = insertEvent();

        edit(eventId, ORGANIZER, validJson(" ", "10"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.title").value("Title is required"));
    }

    @Test
    void savesTheTicketLinkOfANewEvent() throws Exception {
        MvcResult result = create(OTHER_USER,
                withTicketUrl(validJson(TEST_TITLE_PREFIX + " tickets", "10"), TICKET_URL))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ticketUrl").value(TICKET_URL))
                .andReturn();
        Number id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(get("/events/{id}", id).header(HttpHeaders.AUTHORIZATION, tokens.bearer(OTHER_USER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticketUrl").value(TICKET_URL));
    }

    @Test
    void allowsAnEventWithoutATicketLink() throws Exception {
        create(OTHER_USER, validJson(TEST_TITLE_PREFIX + " no tickets", "10"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ticketUrl").value(nullValue()));
    }

    @Test
    void letsTheOrganizerAddChangeAndRemoveTheTicketLink() throws Exception {
        Long eventId = insertEvent();
        String json = validJson(TEST_TITLE_PREFIX + " edited tickets", "10");

        edit(eventId, ORGANIZER, withTicketUrl(json, TICKET_URL)).andExpect(status().isOk());
        assertThat(savedTicketUrl(eventId)).isEqualTo(TICKET_URL);

        edit(eventId, ORGANIZER, withTicketUrl(json, NEW_TICKET_URL)).andExpect(status().isOk());
        assertThat(savedTicketUrl(eventId)).isEqualTo(NEW_TICKET_URL);

        edit(eventId, ORGANIZER, json)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticketUrl").value(nullValue()));
        assertThat(savedTicketUrl(eventId)).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "eventim", "www.eventim.ro", "ftp://eventim.ro", "javascript:alert(1)", "https://",
            "https://eventim", "https://eventim.ro/my event"})
    void rejectsAnInvalidTicketLink(String ticketUrl) throws Exception {
        create(OTHER_USER, withTicketUrl(validJson(TEST_TITLE_PREFIX + " bad tickets", "10"), ticketUrl))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.ticketUrl")
                        .value("Ticket link must be a valid http:// or https:// address"));
    }

    @Test
    void rejectsATicketLinkThatIsTooLong() throws Exception {
        String ticketUrl = "https://www.eventim.ro/" + "a".repeat(TICKET_URL_MAX_LENGTH);

        create(OTHER_USER, withTicketUrl(validJson(TEST_TITLE_PREFIX + " long tickets", "10"), ticketUrl))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.ticketUrl").value("Ticket link is too long"));
    }

    private String savedTicketUrl(Long eventId) {
        return jdbc.queryForObject("SELECT ticket_url FROM events WHERE id = ?", String.class, eventId);
    }

    private static String withTicketUrl(String json, String ticketUrl) {
        return json.replace("{", "{ \"ticketUrl\": \"%s\",".formatted(ticketUrl));
    }

    private ResultActions create(long userId, String json) throws Exception {
        return mockMvc.perform(post("/events").header(HttpHeaders.AUTHORIZATION, tokens.bearer(userId))
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions edit(long eventId, long userId, String json) throws Exception {
        return mockMvc.perform(put("/events/{id}", eventId).header(HttpHeaders.AUTHORIZATION, tokens.bearer(userId))
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private Long insertEvent() {
        return jdbc.queryForObject("""
                INSERT INTO events (title, category, starts_at, ends_at, city, location_name, latitude, longitude,
                                    organizer_id)
                VALUES (?, 'OTHER', now() + interval '1 day', now() + interval '2 days', 'Cluj-Napoca',
                        'Test location', ?, ?, ?)
                RETURNING id
                """, Long.class, TEST_TITLE_PREFIX + " seed", LATITUDE, LONGITUDE, ORGANIZER);
    }

    private static String validJson(String title, String capacity) {
        return validJson(title, capacity, NO_COORDINATE, NO_COORDINATE);
    }

    private static String validJson(String title, String capacity, String latitude, String longitude) {
        Instant startsAt = Instant.now().plus(1, ChronoUnit.DAYS);
        return eventJson(title, startsAt, startsAt.plus(EVENT_LENGTH_HOURS, ChronoUnit.HOURS), capacity,
                latitude, longitude);
    }

    private static String eventJson(String title, Instant startsAt, Instant endsAt, String capacity) {
        return eventJson(title, startsAt, endsAt, capacity, NO_COORDINATE, NO_COORDINATE);
    }

    private static String eventJson(String title, Instant startsAt, Instant endsAt, String capacity,
                                    String latitude, String longitude) {
        return """
                {
                  "title": "%s",
                  "description": "Bring snacks",
                  "category": "TECH",
                  "startsAt": "%s",
                  "endsAt": "%s",
                  "locationName": "Test location",
                  "city": "Cluj-Napoca",
                  "capacity": %s,
                  "latitude": %s,
                  "longitude": %s
                }
                """.formatted(title, startsAt, endsAt, capacity, latitude, longitude);
    }
}