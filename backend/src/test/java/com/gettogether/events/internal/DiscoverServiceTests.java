package com.gettogether.events.internal;

import com.gettogether.events.EventQuery;
import com.gettogether.events.EventRanker;
import com.gettogether.events.EventSort;
import com.gettogether.events.EventSummary;
import com.gettogether.events.RankedEvent;
import com.gettogether.participation.ParticipationApi;
import com.gettogether.participation.ParticipationStatus;
import com.gettogether.shared.EventCategory;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DiscoverServiceTests {

    private static final long USER_ID = 1L;
    private static final MapArea AREA = new MapArea(null, null, null, null);
    private static final EventQuery STARTS_AT_QUERY = EventQuery.all();
    private static final EventQuery FOR_YOU_QUERY =
            new EventQuery(null, null, null, null, null, null, null, null, null, null, EventSort.FOR_YOU, null);

    private final EventService eventService = mock(EventService.class);
    private final EventRanker eventRanker = mock(EventRanker.class);
    private final ParticipationApi participationApi = mock(ParticipationApi.class);
    private final DiscoverService service = new DiscoverService(eventService, eventRanker, participationApi);

    @Test
    void otherSortsKeepTheDatabasePagingAndDoNotRank() {
        Pageable pageable = PageRequest.of(2, 10);
        Page<EventSummary> page = new PageImpl<>(List.of(summary(1)), pageable, 21);
        when(eventService.find(List.of(), STARTS_AT_QUERY, AREA, pageable)).thenReturn(page);

        Page<EventSummary> result = service.find(USER_ID, STARTS_AT_QUERY, AREA, true, pageable);

        assertThat((Object) result).isSameAs(page);
        verifyNoInteractions(eventRanker);
    }

    @Test
    void forYouRanksEveryMatchAndPagesTheRankedList() {
        List<EventSummary> candidates = List.of(summary(1), summary(2), summary(3), summary(4), summary(5));
        when(eventService.findAll(List.of(), FOR_YOU_QUERY, AREA)).thenReturn(candidates);
        when(eventRanker.rank(USER_ID, candidates)).thenReturn(List.of(
                ranked(4, true), ranked(2, false), ranked(5, false), ranked(1, false), ranked(3, false)));

        Page<EventSummary> first = forYou(PageRequest.of(0, 2));
        Page<EventSummary> second = forYou(PageRequest.of(1, 2));
        Page<EventSummary> third = forYou(PageRequest.of(2, 2));

        assertThat(first.getContent()).containsExactly(summary(4, true), summary(2));
        assertThat(second.getContent()).containsExactly(summary(5), summary(1));
        assertThat(third.getContent()).containsExactly(summary(3));
        assertThat(first.getTotalElements()).isEqualTo(5L);
        assertThat(first.getTotalPages()).isEqualTo(3);
        assertThat(first.isLast()).isFalse();
        assertThat(second.isLast()).isFalse();
        assertThat(third.isLast()).isTrue();
        verify(eventService, times(3)).findAll(List.of(), FOR_YOU_QUERY, AREA);
    }

    @Test
    void forYouRanksMoreThanTwoHundredMatchesAndReachesTheLastPage() {
        List<EventSummary> candidates = LongStream.rangeClosed(1, 450).mapToObj(DiscoverServiceTests::summary).toList();
        List<RankedEvent> reversed = new ArrayList<>(candidates.stream().map(event -> new RankedEvent(event, 0, false)).toList());
        Collections.reverse(reversed);
        when(eventService.findAll(List.of(), FOR_YOU_QUERY, AREA)).thenReturn(candidates);
        when(eventRanker.rank(USER_ID, candidates)).thenReturn(reversed);

        Page<EventSummary> first = forYou(PageRequest.of(0, 200));
        Page<EventSummary> last = forYou(PageRequest.of(2, 200));

        assertThat(first.getContent()).hasSize(200);
        assertThat(first.getTotalElements()).isEqualTo(450L);
        assertThat(first.getTotalPages()).isEqualTo(3);
        assertThat(first.isLast()).isFalse();
        assertThat(last.getContent()).hasSize(50);
        assertThat(last.getContent().getFirst().id()).isEqualTo(50L);
        assertThat(last.getContent().getLast().id()).isEqualTo(1L);
        assertThat(last.isLast()).isTrue();
    }

    @Test
    void returnsAnEmptyLastPageBeyondTheRankedEvents() {
        List<EventSummary> candidates = List.of(summary(1), summary(2), summary(3));
        when(eventService.findAll(List.of(), FOR_YOU_QUERY, AREA)).thenReturn(candidates);
        when(eventRanker.rank(USER_ID, candidates))
                .thenReturn(List.of(ranked(3, false), ranked(2, false), ranked(1, false)));

        Page<EventSummary> beyond = forYou(PageRequest.of(5, 2));

        assertThat(beyond.getContent()).isEmpty();
        assertThat(beyond.isLast()).isTrue();
        assertThat(beyond.getTotalElements()).isEqualTo(3L);
    }

    @Test
    void forYouWithoutMatchesIsAnEmptyLastPage() {
        when(eventService.findAll(List.of(), FOR_YOU_QUERY, AREA)).thenReturn(List.of());

        Page<EventSummary> result = forYou(PageRequest.of(0, 10));

        assertThat(result.getContent()).isEmpty();
        assertThat(result.getTotalElements()).isEqualTo(0L);
        assertThat(result.isLast()).isTrue();
    }

    @Test
    void leavesJoinedEventsOutOfEverySortOnlyWhenAsked() {
        Pageable pageable = PageRequest.of(0, 10);
        List<Long> joined = List.of(1L);
        Page<EventSummary> page = new PageImpl<>(List.of(summary(2)), pageable, 1);
        Page<EventSummary> pageWithJoined = new PageImpl<>(List.of(summary(1), summary(2)), pageable, 2);
        when(participationApi.listEventsFor(USER_ID, ParticipationStatus.GOING)).thenReturn(joined);
        when(eventService.find(joined, STARTS_AT_QUERY, AREA, pageable)).thenReturn(page);
        when(eventService.find(List.of(), STARTS_AT_QUERY, AREA, pageable)).thenReturn(pageWithJoined);
        when(eventService.findAll(joined, FOR_YOU_QUERY, AREA)).thenReturn(List.of(summary(2)));
        when(eventRanker.rank(USER_ID, List.of(summary(2)))).thenReturn(List.of(ranked(2, false)));

        assertThat((Object) service.find(USER_ID, STARTS_AT_QUERY, AREA, true, pageable)).isSameAs(page);
        assertThat((Object) service.find(USER_ID, STARTS_AT_QUERY, AREA, false, pageable)).isSameAs(pageWithJoined);
        assertThat(forYou(pageable).getContent()).containsExactly(summary(2));
    }

    private Page<EventSummary> forYou(Pageable pageable) {
        return service.find(USER_ID, FOR_YOU_QUERY, AREA, true, pageable);
    }

    private static RankedEvent ranked(long id, boolean forYou) {
        return new RankedEvent(summary(id), 0, forYou);
    }

    private static EventSummary summary(long id) {
        return summary(id, false);
    }

    private static EventSummary summary(long id, boolean forYou) {
        Instant start = Instant.parse("2030-06-01T10:00:00Z");
        return new EventSummary(id, "Event " + id, EventCategory.TECH, start, start.plusSeconds(3600), "Cluj-Napoca",
                "Main square", 46.77, 23.59, "https://example.test/" + id + ".png", 50, 4, "Ana", forYou);
    }
}
