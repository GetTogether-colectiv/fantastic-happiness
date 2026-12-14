package com.gettogether.planner.internal;

import com.gettogether.calendar.AvailabilityFilter;
import com.gettogether.calendar.BusySlot;
import com.gettogether.calendar.CalendarApi;
import com.gettogether.events.EventQuery;
import com.gettogether.events.EventRanker;
import com.gettogether.events.EventSummary;
import com.gettogether.events.EventsApi;
import com.gettogether.events.RankedEvent;
import com.gettogether.participation.ParticipationApi;
import com.gettogether.participation.ParticipationStatus;
import com.gettogether.shared.BadRequestException;
import com.gettogether.shared.EventCategory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DayPlannerTests {

    private static final long USER_ID = 1L;
    private static final String CITY = "Cluj-Napoca";
    private static final LocalDate SATURDAY = LocalDate.of(2026, 12, 19);
    private static final LocalTime TEN = LocalTime.of(10, 0);
    private static final LocalTime ELEVEN_PM = LocalTime.of(23, 0);
    private static final Instant NOW = Instant.parse("2026-12-14T10:00:00Z");

    private static final double SQUARE_LATITUDE = 46.7700;
    private static final double SQUARE_LONGITUDE = 23.5900;
    /** About 0.9 km north of the square: an 11 minute walk. */
    private static final double PARK_LATITUDE = 46.7781;

    private final EventsApi eventsApi = mock(EventsApi.class);
    private final ParticipationApi participationApi = mock(ParticipationApi.class);
    private final EventRanker eventRanker = mock(EventRanker.class);
    private final CalendarApi calendarApi = mock(CalendarApi.class);
    private final DayPlanner planner = new DayPlanner(eventsApi, participationApi, eventRanker, calendarApi);

    private final Map<Long, Integer> scores = new HashMap<>();

    @BeforeEach
    void rankByGivenScores() {
        when(eventRanker.rank(eq(USER_ID), anyList())).thenAnswer(invocation -> {
            List<EventSummary> events = invocation.getArgument(1);
            return events.stream()
                    .map(event -> new RankedEvent(event, scores.getOrDefault(event.id(), 0), false))
                    .toList();
        });
        going();
        notInterested();
    }

    @Test
    void keepsTheBetterOfTwoOverlappingEventsAndSortsTheStopsByStartTime() {
        EventSummary evening = atSquare(1L, "19:00", "21:00");
        EventSummary lunch = atSquare(2L, "12:00", "14:00");
        EventSummary lunchOverlap = atSquare(3L, "13:00", "15:00");
        candidates(evening, lunch, lunchOverlap);
        scores.putAll(Map.of(1L, 1, 2L, 2, 3L, 5));

        assertThat(ids(plan())).containsExactly(3L, 1L);
    }

    @Test
    void leavesTimeToWalkFromThePreviousStopAndToTheNextOne() {
        EventSummary anchor = atSquare(1L, "14:00", "16:00");
        EventSummary tooCloseBefore = inPark(2L, "12:00", "13:55");
        EventSummary tooCloseAfter = inPark(3L, "16:05", "18:00");
        EventSummary walkableAfter = inPark(4L, "16:11", "18:00");
        candidates(anchor, tooCloseBefore, tooCloseAfter, walkableAfter);
        scores.putAll(Map.of(1L, 9, 2L, 8, 3L, 7, 4L, 1));

        List<PlannedStop> stops = plan();

        assertThat(ids(stops)).containsExactly(1L, 4L);
        assertThat(stops.get(0).walkMinutesFromPrevious()).isNull();
        assertThat(stops.get(0).distanceFromPreviousKm()).isNull();
        assertThat(stops.get(1).walkMinutesFromPrevious()).isEqualTo(11);
        assertThat(stops.get(1).distanceFromPreviousKm()).isEqualTo(0.9);
    }

    @Test
    void eventsWithoutCoordinatesOnlyNeedToNotOverlap() {
        EventSummary first = atSquare(1L, "12:00", "14:00");
        EventSummary online = event(2L, "14:00", "15:00", null, null);
        candidates(first, online);

        List<PlannedStop> stops = plan();

        assertThat(ids(stops)).containsExactly(1L, 2L);
        assertThat(stops.get(1).walkMinutesFromPrevious()).isNull();
    }

    @Test
    void alwaysKeepsJoinedEventsAndFitsTheOthersAroundThem() {
        EventSummary joined = atSquare(1L, "15:00", "17:00");
        EventSummary bestButClashing = atSquare(2L, "16:00", "18:00");
        EventSummary fitsBefore = atSquare(3L, "12:00", "14:00");
        going(1L);
        when(eventsApi.findByIds(Set.of(1L))).thenReturn(List.of(joined));
        candidates(bestButClashing, fitsBefore);
        scores.putAll(Map.of(2L, 9, 3L, 1));

        List<PlannedStop> stops = planExcluding(List.of(1L));

        assertThat(ids(stops)).containsExactly(3L, 1L);
        assertThat(stops).extracting(PlannedStop::alreadyGoing).containsExactly(false, true);
    }

    @Test
    void keepsJoinedEventsThatOverlapTheWindowEvenWhenTheyStartBeforeIt() {
        EventSummary joinedMorning = atSquare(1L, "09:00", "11:00");
        EventSummary joinedElsewhere = new EventSummary(2L, "Elsewhere", EventCategory.MUSIC,
                local("12:00"), local("13:00"), "Turda", "Somewhere", null, null, null, null, 0, "Organizer");
        EventSummary clashingWithMorning = atSquare(3L, "10:30", "12:00");
        going(1L, 2L);
        when(eventsApi.findByIds(Set.of(1L, 2L))).thenReturn(List.of(joinedMorning, joinedElsewhere));
        candidates(clashingWithMorning);

        assertThat(ids(plan())).containsExactly(1L);
    }

    @Test
    void doesNotSuggestExcludedJoinedOrUnwantedEvents() {
        going(5L);
        notInterested(6L);
        when(eventsApi.findByIds(Set.of(5L))).thenReturn(List.of());
        candidates();

        planExcluding(List.of(7L, 8L));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<Long>> excluded = ArgumentCaptor.forClass(Collection.class);
        ArgumentCaptor<EventQuery> query = ArgumentCaptor.forClass(EventQuery.class);
        verify(eventsApi).findUpcoming(excluded.capture(), query.capture(), anyInt());
        assertThat(excluded.getValue()).containsExactlyInAnyOrder(5L, 6L, 7L, 8L);
        assertThat(query.getValue().city()).isEqualTo(CITY);
        assertThat(query.getValue().from()).isEqualTo(Instant.parse("2026-12-19T08:00:00Z"));
        assertThat(query.getValue().to()).isEqualTo(Instant.parse("2026-12-19T21:00:00Z"));
    }

    @Test
    void skipsEventsThatEndAfterTheWindowAreFullOrHaveStarted() {
        EventSummary late = atSquare(1L, "22:00", "23:30");
        EventSummary full = new EventSummary(2L, "Full", EventCategory.MUSIC, local("12:00"), local("13:00"), CITY,
                "Somewhere", null, null, null, 10, 10, "Organizer");
        EventSummary fine = atSquare(3L, "18:00", "19:00");
        candidates(late, full, fine);

        assertThat(ids(plan())).containsExactly(3L);

        EventSummary startedToday = event(4L, "08:00", "12:00", null, null);
        candidates(startedToday);
        Instant duringIt = Instant.parse("2026-12-19T07:00:00Z");
        assertThat(planner.plan(USER_ID, CITY, SATURDAY, LocalTime.of(9, 0), ELEVEN_PM, List.of(), duringIt))
                .isEmpty();
    }

    @Test
    void respectsBusySlotsWhenACalendarIsConnected() {
        EventSummary busy = atSquare(1L, "12:00", "14:00");
        EventSummary free = atSquare(2L, "18:00", "19:00");
        candidates(busy, free);
        when(calendarApi.isConnected(USER_ID)).thenReturn(true);
        when(calendarApi.availabilityFilter(eq(USER_ID), any(), any())).thenReturn(new AvailabilityFilter(
                List.of(new BusySlot(local("13:00"), local("13:30"))), false));

        assertThat(ids(plan())).containsExactly(2L);
    }

    @Test
    void doesNotReadTheCalendarWhenItIsNotConnected() {
        candidates(atSquare(1L, "12:00", "14:00"));

        assertThat(ids(plan())).containsExactly(1L);
        verify(calendarApi, never()).availabilityFilter(any(), any(), any());
    }

    @Test
    void rejectsAWindowThatDoesNotEndAfterItStartsAndDaysInThePast() {
        assertThatThrownBy(() -> planner.plan(USER_ID, CITY, SATURDAY, ELEVEN_PM, TEN, List.of(), NOW))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> planner.plan(USER_ID, CITY, LocalDate.of(2026, 12, 13), TEN, ELEVEN_PM, List.of(),
                NOW)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> planner.plan(USER_ID, " ", SATURDAY, TEN, ELEVEN_PM, List.of(), NOW))
                .isInstanceOf(BadRequestException.class);
    }

    private List<PlannedStop> plan() {
        return planExcluding(List.of());
    }

    private List<PlannedStop> planExcluding(List<Long> excludeIds) {
        return planner.plan(USER_ID, CITY, SATURDAY, TEN, ELEVEN_PM, excludeIds, NOW);
    }

    private void candidates(EventSummary... events) {
        when(eventsApi.findUpcoming(any(), any(), anyInt())).thenReturn(List.of(events));
    }

    private void going(Long... ids) {
        when(participationApi.listEventsFor(USER_ID, ParticipationStatus.GOING)).thenReturn(List.of(ids));
    }

    private void notInterested(Long... ids) {
        when(participationApi.listEventsFor(USER_ID, ParticipationStatus.NOT_INTERESTED)).thenReturn(List.of(ids));
    }

    private static List<Long> ids(List<PlannedStop> stops) {
        return stops.stream().map(stop -> stop.event().id()).toList();
    }

    private static EventSummary atSquare(Long id, String startsAt, String endsAt) {
        return event(id, startsAt, endsAt, SQUARE_LATITUDE, SQUARE_LONGITUDE);
    }

    private static EventSummary inPark(Long id, String startsAt, String endsAt) {
        return event(id, startsAt, endsAt, PARK_LATITUDE, SQUARE_LONGITUDE);
    }

    private static EventSummary event(Long id, String startsAt, String endsAt, Double latitude, Double longitude) {
        return new EventSummary(id, "Event " + id, EventCategory.MUSIC, local(startsAt), local(endsAt), CITY,
                "Somewhere", latitude, longitude, null, null, 0, "Organizer");
    }

    private static Instant local(String time) {
        return SATURDAY.atTime(LocalTime.parse(time)).atZone(DayPlanner.EVENTS_TIME_ZONE).toInstant();
    }
}
