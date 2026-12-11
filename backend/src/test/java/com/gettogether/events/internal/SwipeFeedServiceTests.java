package com.gettogether.events.internal;

import com.gettogether.calendar.AvailabilityFilter;
import com.gettogether.calendar.BusySlot;
import com.gettogether.calendar.CalendarApi;
import com.gettogether.events.EventQuery;
import com.gettogether.events.EventSummary;
import com.gettogether.events.EventTime;
import com.gettogether.events.EventsApi;
import com.gettogether.participation.ParticipationApi;
import com.gettogether.participation.ParticipationStatus;
import com.gettogether.shared.BadRequestException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SwipeFeedServiceTests {

    private static final long USER_ID = 1L;
    private static final long FIRST_EVENT = 11L;
    private static final long SECOND_EVENT = 12L;
    private static final int SIZE = 3;
    private static final EventQuery QUERY = EventQuery.all();
    private static final Instant BUSY_DAY = Instant.parse("2030-01-01T00:00:00Z");
    private static final Instant FREE_DAY = BUSY_DAY.plus(1, ChronoUnit.DAYS);
    private static final int BATCH_SIZE = 1 + SwipeFeedService.EXTRA_CANDIDATES;

    private final EventsApi eventsApi = mock(EventsApi.class);
    private final ParticipationApi participationApi = mock(ParticipationApi.class);
    private final CalendarApi calendarApi = mock(CalendarApi.class);
    private final SwipeFeedService service =
            new SwipeFeedService(eventsApi, participationApi, new EventAvailability(calendarApi));

    @Test
    void combinesBothStatusesAndDelegatesOrderingAndLimitingToEvents() {
        when(participationApi.listEventsFor(USER_ID, ParticipationStatus.GOING)).thenReturn(List.of(FIRST_EVENT));
        when(participationApi.listEventsFor(USER_ID, ParticipationStatus.NOT_INTERESTED))
                .thenReturn(List.of(SECOND_EVENT));
        List<EventSummary> result = List.of(mock(EventSummary.class));
        when(eventsApi.findUpcoming(Set.of(FIRST_EVENT, SECOND_EVENT), QUERY, SIZE)).thenReturn(result);

        assertThat(service.findFeed(USER_ID, QUERY, SIZE, false))
                .isEqualTo(new SwipeFeedResponse(result, 0, false));
        verify(eventsApi).findUpcoming(Set.of(FIRST_EVENT, SECOND_EVENT), QUERY, SIZE);
    }

    @Test
    void supportsAUserWithoutRecordedDecisionsAndAnEmptyFeed() {
        when(participationApi.listEventsFor(USER_ID, ParticipationStatus.GOING)).thenReturn(List.of());
        when(participationApi.listEventsFor(USER_ID, ParticipationStatus.NOT_INTERESTED)).thenReturn(List.of());
        when(eventsApi.findUpcoming(Set.of(), QUERY, SIZE)).thenReturn(List.of());

        assertThat(service.findFeed(USER_ID, QUERY, SIZE, false).content()).isEmpty();
        verify(eventsApi).findUpcoming(Set.of(), QUERY, SIZE);
    }

    @Test
    void loadsExtraCandidatesOnlyWhenHidingBusyEvents() {
        int candidates = SIZE + SwipeFeedService.EXTRA_CANDIDATES;
        when(participationApi.listEventsFor(USER_ID, ParticipationStatus.GOING)).thenReturn(List.of());
        when(participationApi.listEventsFor(USER_ID, ParticipationStatus.NOT_INTERESTED)).thenReturn(List.of());
        when(eventsApi.findUpcoming(Set.of(), QUERY, candidates)).thenReturn(List.of());

        assertThat(service.findFeed(USER_ID, QUERY, SIZE, true).content()).isEmpty();
        verify(eventsApi).findUpcoming(Set.of(), QUERY, candidates);
    }

    @Test
    void passesTheFiltersAndSortingOfTheQueryOn() {
        EventQuery query = new EventQuery("jazz", null, null, EventTime.HAPPENING_NOW, null, null, null, null, null,
                null, null, null);
        when(participationApi.listEventsFor(USER_ID, ParticipationStatus.GOING)).thenReturn(List.of());
        when(participationApi.listEventsFor(USER_ID, ParticipationStatus.NOT_INTERESTED)).thenReturn(List.of());
        when(eventsApi.findUpcoming(Set.of(), query, SIZE)).thenReturn(List.of());

        service.findFeed(USER_ID, query, SIZE, false);

        verify(eventsApi).findUpcoming(Set.of(), query, SIZE);
    }

    @Test
    void refusesToShowEventsThatAlreadyEnded() {
        for (EventTime when : List.of(EventTime.PAST, EventTime.ALL)) {
            EventQuery query = new EventQuery(null, null, null, when, null, null, null, null, null, null, null, null);

            assertThatThrownBy(() -> service.findFeed(USER_ID, query, SIZE, false)).isInstanceOf(BadRequestException.class);
        }
    }

    @Test
    void keepsLoadingBatchesWhenEveryCandidateOverlapsBusyTime() {
        busyAllDay();
        List<EventSummary> busyBatch = busyEvents();
        Set<Long> busyIds = Set.copyOf(busyBatch.stream().map(EventSummary::id).toList());
        EventSummary free = event(1_000L, FREE_DAY);
        when(eventsApi.findUpcoming(Set.of(), QUERY, BATCH_SIZE)).thenReturn(busyBatch);
        when(eventsApi.findUpcoming(busyIds, QUERY, BATCH_SIZE)).thenReturn(List.of(free));

        assertThat(service.findFeed(USER_ID, QUERY, 1, true))
                .isEqualTo(new SwipeFeedResponse(List.of(free), BATCH_SIZE, false));
    }

    @Test
    void stopsAfterTheLastBatchEvenWhenEverythingIsBusy() {
        busyAllDay();
        when(eventsApi.findUpcoming(anySet(), eq(QUERY), anyInt())).thenReturn(busyEvents());

        SwipeFeedResponse feed = service.findFeed(USER_ID, QUERY, 1, true);

        assertThat(feed.content()).isEmpty();
        assertThat(feed.hiddenCount()).isEqualTo(BATCH_SIZE * SwipeFeedService.MAX_BATCHES);
        verify(eventsApi, times(SwipeFeedService.MAX_BATCHES)).findUpcoming(anySet(), eq(QUERY), anyInt());
    }

    private void busyAllDay() {
        when(participationApi.listEventsFor(USER_ID, ParticipationStatus.GOING)).thenReturn(List.of());
        when(participationApi.listEventsFor(USER_ID, ParticipationStatus.NOT_INTERESTED)).thenReturn(List.of());
        when(calendarApi.isConnected(USER_ID)).thenReturn(true);
        when(calendarApi.availabilityFilter(eq(USER_ID), any(), any()))
                .thenReturn(new AvailabilityFilter(List.of(new BusySlot(BUSY_DAY, FREE_DAY)), false));
    }

    /** A full batch of events, all during the busy day. */
    private static List<EventSummary> busyEvents() {
        return LongStream.rangeClosed(1, BATCH_SIZE).mapToObj(id -> event(id, BUSY_DAY)).toList();
    }

    private static EventSummary event(long id, Instant day) {
        Instant start = day.plus(10, ChronoUnit.HOURS);
        return new EventSummary(id, "Event " + id, null, start, start.plus(1, ChronoUnit.HOURS), null, null, null,
                null, null, null, 0, null);
    }
}
