package com.gettogether.events.internal;

import com.gettogether.events.EventRanker;
import com.gettogether.events.EventSummary;
import com.gettogether.events.EventsApi;
import com.gettogether.events.RankedEvent;
import com.gettogether.participation.ParticipationApi;
import com.gettogether.participation.ParticipationStatus;
import com.gettogether.shared.EventCategory;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SwipeFeedServiceTests {

    private static final long USER_ID = 1L;
    private static final long FIRST_EVENT = 11L;
    private static final long SECOND_EVENT = 12L;
    private static final int SIZE = 3;
    private static final int CANDIDATE_POOL = 100;
    private static final Instant START = Instant.parse("2030-01-01T10:00:00Z");

    private final EventsApi eventsApi = mock(EventsApi.class);
    private final ParticipationApi participationApi = mock(ParticipationApi.class);
    private final EventRanker eventRanker = mock(EventRanker.class);
    private final SwipeFeedService service = new SwipeFeedService(eventsApi, participationApi, eventRanker);

    @Test
    void combinesBothStatusesAndRanksAWiderPoolOfCandidates() {
        when(participationApi.listEventsFor(USER_ID, ParticipationStatus.GOING)).thenReturn(List.of(FIRST_EVENT));
        when(participationApi.listEventsFor(USER_ID, ParticipationStatus.NOT_INTERESTED))
                .thenReturn(List.of(SECOND_EVENT));
        List<EventSummary> candidates = List.of(summary(21, false), summary(22, false));
        when(eventsApi.findUpcoming(Set.of(FIRST_EVENT, SECOND_EVENT), CANDIDATE_POOL)).thenReturn(candidates);
        when(eventRanker.rank(USER_ID, candidates))
                .thenReturn(List.of(ranked(22, 1, false), ranked(21, 0, false)));

        assertThat(service.findFeed(USER_ID, SIZE)).extracting(EventSummary::id).containsExactly(22L, 21L);
        verify(eventsApi).findUpcoming(Set.of(FIRST_EVENT, SECOND_EVENT), CANDIDATE_POOL);
        verify(eventRanker).rank(USER_ID, candidates);
    }

    @Test
    void returnsTheBestRankedEventsUpToTheRequestedSize() {
        List<EventSummary> candidates = List.of(summary(21, false), summary(22, false), summary(23, false),
                summary(24, false), summary(25, false));
        when(eventsApi.findUpcoming(Set.of(), CANDIDATE_POOL)).thenReturn(candidates);
        when(eventRanker.rank(USER_ID, candidates)).thenReturn(List.of(
                ranked(25, 3, false), ranked(23, 2, false), ranked(24, 1, false),
                ranked(21, 0, false), ranked(22, 0, false)));

        assertThat(service.findFeed(USER_ID, SIZE)).extracting(EventSummary::id).containsExactly(25L, 23L, 24L);
        assertThat(service.findFeed(USER_ID, 1)).extracting(EventSummary::id).containsExactly(25L);
    }

    @Test
    void keepsEveryFieldAndSetsTheForYouFlagFromTheRanking() {
        List<EventSummary> candidates = List.of(summary(21, false), summary(22, false));
        when(eventsApi.findUpcoming(Set.of(), CANDIDATE_POOL)).thenReturn(candidates);
        when(eventRanker.rank(USER_ID, candidates))
                .thenReturn(List.of(ranked(21, 3, true), ranked(22, 1, false)));

        assertThat(service.findFeed(USER_ID, SIZE)).containsExactly(summary(21, true), summary(22, false));
    }

    @Test
    void neverFetchesFewerCandidatesThanTheRequestedSize() {
        int largeSize = 150;
        when(eventsApi.findUpcoming(Set.of(), largeSize)).thenReturn(List.of());

        assertThat(service.findFeed(USER_ID, largeSize)).isEmpty();
        verify(eventsApi).findUpcoming(Set.of(), largeSize);
    }

    @Test
    void supportsAUserWithoutRecordedDecisionsAndAnEmptyFeed() {
        when(participationApi.listEventsFor(USER_ID, ParticipationStatus.GOING)).thenReturn(List.of());
        when(participationApi.listEventsFor(USER_ID, ParticipationStatus.NOT_INTERESTED)).thenReturn(List.of());
        when(eventsApi.findUpcoming(Set.of(), CANDIDATE_POOL)).thenReturn(List.of());

        assertThat(service.findFeed(USER_ID, SIZE)).isEmpty();
        verify(eventsApi).findUpcoming(Set.of(), CANDIDATE_POOL);
    }

    private static RankedEvent ranked(long id, int score, boolean forYou) {
        return new RankedEvent(summary(id, false), score, forYou);
    }

    private static EventSummary summary(long id, boolean forYou) {
        return new EventSummary(id, "Event " + id, EventCategory.MUSIC, START, START.plusSeconds(3600),
                "Cluj-Napoca", "Main square", 46.77, 23.59, "https://example.test/" + id + ".png", 50, 4, "Ana",
                forYou);
    }
}