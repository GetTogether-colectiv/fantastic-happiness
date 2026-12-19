package com.gettogether.events.internal;

import com.gettogether.calendar.AvailabilityFilter;
import com.gettogether.calendar.BusySlot;
import com.gettogether.calendar.CalendarApi;
import com.gettogether.events.EventQuery;
import com.gettogether.events.EventRanker;
import com.gettogether.events.EventSort;
import com.gettogether.events.EventSummary;
import com.gettogether.events.EventTime;
import com.gettogether.events.EventsApi;
import com.gettogether.events.RankedEvent;
import com.gettogether.participation.ParticipationApi;
import com.gettogether.participation.ParticipationStatus;
import com.gettogether.shared.BadRequestException;
import com.gettogether.shared.EventCategory;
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
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SwipeFeedServiceTests {

    private static final long USER_ID = 1L;
    private static final long FIRST_EVENT = 11L;
    private static final long SECOND_EVENT = 12L;
    private static final int SIZE = 3;
    private static final EventQuery QUERY = EventQuery.all();
    private static final EventQuery FOR_YOU_QUERY =
            new EventQuery(null, null, null, null, null, null, null, null, null, null, EventSort.FOR_YOU, null);
    private static final Instant START = Instant.parse("2030-01-01T10:00:00Z");
    private static final Instant BUSY_DAY = Instant.parse("2030-01-01T00:00:00Z");
    private static final Instant FREE_DAY = BUSY_DAY.plus(1, ChronoUnit.DAYS);
    private static final int BATCH_SIZE = 1 + SwipeFeedService.EXTRA_CANDIDATES;

    private final EventsApi eventsApi = mock(EventsApi.class);
    private final ParticipationApi participationApi = mock(ParticipationApi.class);
    private final CalendarApi calendarApi = mock(CalendarApi.class);
    private final EventRanker eventRanker = mock(EventRanker.class);
    private final SwipeFeedService service = new SwipeFeedService(eventsApi, participationApi,
            new EventAvailability(calendarApi), eventRanker);

    @Test
    void excludesEventsTheUserAlreadyDecidedAbout() {
        when(participationApi.listEventsFor(USER_ID, ParticipationStatus.GOING)).thenReturn(List.of(FIRST_EVENT));
        when(participationApi.listEventsFor(USER_ID, ParticipationStatus.NOT_INTERESTED))
                .thenReturn(List.of(SECOND_EVENT));
        List<EventSummary> result = List.of(mock(EventSummary.class));
        when(eventsApi.findUpcoming(Set.of(FIRST_EVENT, SECOND_EVENT), QUERY, SIZE)).thenReturn(result);

        assertThat(service.findFeed(USER_ID, QUERY, SIZE, false, true))
                .isEqualTo(new SwipeFeedResponse(result, 0, false, List.of()));
        verify(eventsApi).findUpcoming(Set.of(FIRST_EVENT, SECOND_EVENT), QUERY, SIZE);
    }

    @Test
    void supportsAUserWithoutRecordedDecisionsAndAnEmptyFeed() {
        when(participationApi.listEventsFor(USER_ID, ParticipationStatus.GOING)).thenReturn(List.of());
        when(participationApi.listEventsFor(USER_ID, ParticipationStatus.NOT_INTERESTED)).thenReturn(List.of());
        when(eventsApi.findUpcoming(Set.of(), QUERY, SIZE)).thenReturn(List.of());

        assertThat(service.findFeed(USER_ID, QUERY, SIZE, false, true).content()).isEmpty();
        verify(eventsApi).findUpcoming(Set.of(), QUERY, SIZE);
    }

    @Test
    void loadsExtraCandidatesOnlyWhenHidingBusyEvents() {
        int candidates = SIZE + SwipeFeedService.EXTRA_CANDIDATES;
        when(participationApi.listEventsFor(USER_ID, ParticipationStatus.GOING)).thenReturn(List.of());
        when(participationApi.listEventsFor(USER_ID, ParticipationStatus.NOT_INTERESTED)).thenReturn(List.of());
        when(eventsApi.findUpcoming(Set.of(), QUERY, candidates)).thenReturn(List.of());

        assertThat(service.findFeed(USER_ID, QUERY, SIZE, true, true).content()).isEmpty();
        verify(eventsApi).findUpcoming(Set.of(), QUERY, candidates);
    }

    @Test
    void passesTheFiltersAndSortingOfTheQueryOn() {
        EventQuery query = new EventQuery("jazz", null, null, EventTime.HAPPENING_NOW, null, null, null, null, null,
                null, null, null);
        when(participationApi.listEventsFor(USER_ID, ParticipationStatus.GOING)).thenReturn(List.of());
        when(participationApi.listEventsFor(USER_ID, ParticipationStatus.NOT_INTERESTED)).thenReturn(List.of());
        when(eventsApi.findUpcoming(Set.of(), query, SIZE)).thenReturn(List.of());

        service.findFeed(USER_ID, query, SIZE, false, true);

        verify(eventsApi).findUpcoming(Set.of(), query, SIZE);
    }

    @Test
    void refusesToShowEventsThatAlreadyEnded() {
        for (EventTime when : List.of(EventTime.PAST, EventTime.ALL)) {
            EventQuery query = new EventQuery(null, null, null, when, null, null, null, null, null, null, null, null);

            assertThatThrownBy(() -> service.findFeed(USER_ID, query, SIZE, false, true)).isInstanceOf(BadRequestException.class);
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

        assertThat(service.findFeed(USER_ID, QUERY, 1, true, true))
                .isEqualTo(new SwipeFeedResponse(List.of(free), BATCH_SIZE, false, List.of()));
    }

    @Test
    void stopsAfterTheLastBatchEvenWhenEverythingIsBusy() {
        busyAllDay();
        when(eventsApi.findUpcoming(anySet(), eq(QUERY), anyInt())).thenReturn(busyEvents());

        SwipeFeedResponse feed = service.findFeed(USER_ID, QUERY, 1, true, true);

        assertThat(feed.content()).isEmpty();
        assertThat(feed.hiddenCount()).isEqualTo(BATCH_SIZE * SwipeFeedService.MAX_BATCHES);
        verify(eventsApi, times(SwipeFeedService.MAX_BATCHES)).findUpcoming(anySet(), eq(QUERY), anyInt());
    }

    @Test
    void doesNotRankWhenAnotherSortIsAsked() {
        noDecisions();
        when(eventsApi.findUpcoming(Set.of(), QUERY, SIZE)).thenReturn(List.of());

        service.findFeed(USER_ID, QUERY, SIZE, false, true);

        verifyNoInteractions(eventRanker);
    }

    @Test
    void forYouRanksEveryMatchAndReturnsTheBestOnes() {
        when(participationApi.listEventsFor(USER_ID, ParticipationStatus.GOING)).thenReturn(List.of(FIRST_EVENT));
        when(participationApi.listEventsFor(USER_ID, ParticipationStatus.NOT_INTERESTED))
                .thenReturn(List.of(SECOND_EVENT));
        List<EventSummary> candidates = List.of(summary(21), summary(22), summary(23), summary(24), summary(25));
        when(eventsApi.findUpcoming(Set.of(FIRST_EVENT, SECOND_EVENT), FOR_YOU_QUERY, Integer.MAX_VALUE))
                .thenReturn(candidates);
        when(eventRanker.rank(USER_ID, candidates)).thenReturn(List.of(
                ranked(25, true), ranked(23, false), ranked(24, false), ranked(21, false), ranked(22, false)));

        SwipeFeedResponse feed = service.findFeed(USER_ID, FOR_YOU_QUERY, SIZE, false, true);

        assertThat(feed.content()).extracting(EventSummary::id).containsExactly(25L, 23L, 24L);
        assertThat(feed.hiddenCount()).isZero();
        assertThat(feed.calendarUnavailable()).isFalse();
        verify(eventsApi).findUpcoming(Set.of(FIRST_EVENT, SECOND_EVENT), FOR_YOU_QUERY, Integer.MAX_VALUE);
        verify(eventRanker).rank(USER_ID, candidates);
    }

    @Test
    void forYouKeepsEveryFieldAndSetsTheFlagFromTheRanking() {
        noDecisions();
        List<EventSummary> candidates = List.of(summary(21), summary(22));
        when(eventsApi.findUpcoming(Set.of(), FOR_YOU_QUERY, Integer.MAX_VALUE)).thenReturn(candidates);
        when(eventRanker.rank(USER_ID, candidates)).thenReturn(List.of(ranked(21, true), ranked(22, false)));

        assertThat(service.findFeed(USER_ID, FOR_YOU_QUERY, SIZE, false, true).content())
                .containsExactly(summary(21, true), summary(22, false));
    }

    @Test
    void forYouHidesBusyEventsFromTheRankedListAndCountsThem() {
        busyAllDay();
        EventSummary busy = event(1L, BUSY_DAY);
        EventSummary freeFirst = event(2L, FREE_DAY);
        EventSummary freeSecond = event(3L, FREE_DAY);
        List<EventSummary> candidates = List.of(freeSecond, busy, freeFirst);
        when(eventsApi.findUpcoming(Set.of(), FOR_YOU_QUERY, Integer.MAX_VALUE)).thenReturn(candidates);
        when(eventRanker.rank(USER_ID, candidates)).thenReturn(List.of(
                new RankedEvent(busy, 3, true), new RankedEvent(freeFirst, 2, false),
                new RankedEvent(freeSecond, 0, false)));

        SwipeFeedResponse feed = service.findFeed(USER_ID, FOR_YOU_QUERY, 2, true, true);

        assertThat(feed.content()).extracting(EventSummary::id).containsExactly(2L, 3L);
        assertThat(feed.hiddenCount()).isEqualTo(1);
        verify(eventsApi).findUpcoming(Set.of(), FOR_YOU_QUERY, Integer.MAX_VALUE);
    }

    @Test
    void forYouWithoutMatchesIsAnEmptyFeed() {
        noDecisions();
        when(eventsApi.findUpcoming(Set.of(), FOR_YOU_QUERY, Integer.MAX_VALUE)).thenReturn(List.of());

        assertThat(service.findFeed(USER_ID, FOR_YOU_QUERY, SIZE, false, true).content()).isEmpty();
    }

    private void noDecisions() {
        when(participationApi.listEventsFor(USER_ID, ParticipationStatus.GOING)).thenReturn(List.of());
        when(participationApi.listEventsFor(USER_ID, ParticipationStatus.NOT_INTERESTED)).thenReturn(List.of());
    }

    private void busyAllDay() {
        noDecisions();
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

    private static RankedEvent ranked(long id, boolean forYou) {
        return new RankedEvent(summary(id), 0, forYou);
    }

    private static EventSummary summary(long id) {
        return summary(id, false);
    }

    private static EventSummary summary(long id, boolean forYou) {
        return new EventSummary(id, "Event " + id, EventCategory.MUSIC, START, START.plusSeconds(3600),
                "Cluj-Napoca", "Main square", 46.77, 23.59, "https://example.test/" + id + ".png", 50, 4, "Ana",
                forYou);
    }
}
