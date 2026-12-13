package com.gettogether.events;

import com.gettogether.TestJwtTokens;
import com.gettogether.TestcontainersConfiguration;
import com.gettogether.calendar.AvailabilityFilter;
import com.gettogether.calendar.BusySlot;
import com.gettogether.calendar.CalendarApi;
import com.gettogether.participation.ParticipationApi;
import com.gettogether.participation.ParticipationStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class EventAvailabilityTests {

    private static final long USER_ID = 1L;
    private static final Instant FIRST_START = Instant.parse("2990-01-01T10:00:00Z");
    private static final String FROM = "2990-01-01T00:00:00Z";
    private static final String TO = "2990-01-02T00:00:00Z";
    private static final int EVENT_COUNT = 4;
    /** Overlaps the 11:00 and 12:00 events, each lasting an hour, and touches neither neighbour. */
    private static final BusySlot BUSY = new BusySlot(FIRST_START.plus(1, ChronoUnit.HOURS),
            FIRST_START.plus(3, ChronoUnit.HOURS));

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestJwtTokens tokens;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ParticipationApi participationApi;

    @MockitoBean
    private CalendarApi calendarApi;

    private final List<Long> eventIds = new ArrayList<>();

    @BeforeEach
    void createEventsAnHourApart() {
        // Hide seed events from this user's swipe feed. The test transaction rolls all changes back.
        jdbc.queryForList("SELECT id FROM events", Long.class)
                .forEach(id -> participationApi.setStatus(USER_ID, id, ParticipationStatus.NOT_INTERESTED));
        for (int index = 0; index < EVENT_COUNT; index++) {
            eventIds.add(createEvent(FIRST_START.plus(index, ChronoUnit.HOURS)));
        }
    }

    @Test
    void hidesEventsOverlappingBusyTimeOnDiscoverAndCountsThem() throws Exception {
        connectedAndBusy();

        events(true)
                .andExpect(jsonPath("$.content[*].id", contains(id(0), id(3))))
                .andExpect(jsonPath("$.hiddenCount").value(2))
                .andExpect(jsonPath("$.calendarUnavailable").value(false));
        // The busy slots are loaded once, for the candidates' whole range.
        verify(calendarApi, times(1)).availabilityFilter(USER_ID, FIRST_START,
                FIRST_START.plus(EVENT_COUNT, ChronoUnit.HOURS));
    }

    @Test
    void showsEverythingWhenTheToggleIsOff() throws Exception {
        connectedAndBusy();

        events(false)
                .andExpect(jsonPath("$.content", hasSize(EVENT_COUNT)))
                .andExpect(jsonPath("$.hiddenCount").value(0));
        verify(calendarApi, never()).availabilityFilter(anyLong(), any(), any());
    }

    @Test
    void ignoresTheToggleWithoutAConnectedCalendar() throws Exception {
        when(calendarApi.isConnected(USER_ID)).thenReturn(false);

        events(true)
                .andExpect(jsonPath("$.content", hasSize(EVENT_COUNT)))
                .andExpect(jsonPath("$.hiddenCount").value(0))
                .andExpect(jsonPath("$.calendarUnavailable").value(false));
        feed(10, true).andExpect(jsonPath("$.content", hasSize(EVENT_COUNT)));
        verify(calendarApi, never()).availabilityFilter(anyLong(), any(), any());
    }

    @Test
    void showsEverythingWithAWarningFlagWhenGoogleFails() throws Exception {
        when(calendarApi.isConnected(USER_ID)).thenReturn(true);
        when(calendarApi.availabilityFilter(eq(USER_ID), any(), any())).thenReturn(AvailabilityFilter.calendarUnavailable());

        events(true)
                .andExpect(jsonPath("$.content", hasSize(EVENT_COUNT)))
                .andExpect(jsonPath("$.hiddenCount").value(0))
                .andExpect(jsonPath("$.calendarUnavailable").value(true));
        feed(10, true)
                .andExpect(jsonPath("$.content", hasSize(EVENT_COUNT)))
                .andExpect(jsonPath("$.calendarUnavailable").value(true));
    }

    @Test
    void swipeFeedSkipsBusyEventsAndStillFillsTheRequestedSize() throws Exception {
        connectedAndBusy();

        feed(2, true)
                .andExpect(jsonPath("$.content[*].id", contains(id(0), id(3))))
                .andExpect(jsonPath("$.hiddenCount").value(2))
                .andExpect(jsonPath("$.calendarUnavailable").value(false));
        // Hidden events after the last card shown are not counted.
        feed(1, true)
                .andExpect(jsonPath("$.content[*].id", contains(id(0))))
                .andExpect(jsonPath("$.hiddenCount").value(0));
        feed(2, false)
                .andExpect(jsonPath("$.content[*].id", contains(id(0), id(1))))
                .andExpect(jsonPath("$.hiddenCount").value(0));
    }

    private void connectedAndBusy() {
        when(calendarApi.isConnected(USER_ID)).thenReturn(true);
        when(calendarApi.availabilityFilter(eq(USER_ID), any(), any()))
                .thenReturn(new AvailabilityFilter(List.of(BUSY), false));
    }

    private ResultActions events(boolean onlyAvailable) throws Exception {
        return mockMvc.perform(get("/events").header(HttpHeaders.AUTHORIZATION, tokens.bearer(USER_ID))
                        .param("from", FROM).param("to", TO).param("onlyAvailable", String.valueOf(onlyAvailable)))
                .andExpect(status().isOk());
    }

    private ResultActions feed(int size, boolean onlyAvailable) throws Exception {
        return mockMvc.perform(get("/participation/feed").header(HttpHeaders.AUTHORIZATION, tokens.bearer(USER_ID))
                        .param("size", String.valueOf(size)).param("onlyAvailable", String.valueOf(onlyAvailable)))
                .andExpect(status().isOk());
    }

    private int id(int index) {
        return eventIds.get(index).intValue();
    }

    private Long createEvent(Instant startsAt) {
        return jdbc.queryForObject("""
                INSERT INTO events (title, category, starts_at, ends_at, city, location_name, capacity, organizer_id)
                VALUES ('Availability test', 'OTHER', ?, ?, 'Cluj-Napoca', 'Test location', 10, ?)
                RETURNING id
                """, Long.class, Timestamp.from(startsAt), Timestamp.from(startsAt.plus(1, ChronoUnit.HOURS)), USER_ID);
    }
}
