package com.gettogether.events.internal;

import com.gettogether.calendar.CalendarApi;
import com.gettogether.events.EventQuery;
import com.gettogether.events.EventSummary;
import com.gettogether.events.EventTime;
import com.gettogether.events.EventsApi;
import com.gettogether.participation.ParticipationApi;
import com.gettogether.participation.ParticipationStatus;
import com.gettogether.shared.BadRequestException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SwipeFeedServiceTests {

    private static final long USER_ID = 1L;
    private static final long FIRST_EVENT = 11L;
    private static final long SECOND_EVENT = 12L;
    private static final int SIZE = 3;
    private static final EventQuery QUERY = EventQuery.all();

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
}
