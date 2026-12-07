package com.gettogether.events.internal;

import com.gettogether.events.EventRanker;
import com.gettogether.events.EventSummary;
import com.gettogether.events.RankedEvent;
import com.gettogether.shared.EventCategory;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DiscoverServiceTests {

    private static final long USER_ID = 1L;
    private static final Sort ORDER_BY_START = Sort.by("startsAt", "id");
    private static final Pageable CANDIDATES = PageRequest.of(0, 200, ORDER_BY_START);
    private static final EventCategory CATEGORY = EventCategory.TECH;
    private static final String CITY = "Cluj-Napoca";
    private static final String SEARCH = "jazz";
    private static final Instant FROM = Instant.parse("2030-01-01T00:00:00Z");
    private static final Instant TO = Instant.parse("2030-12-31T00:00:00Z");
    private static final MapArea AREA = new MapArea(null, null, null, null);

    private final EventService eventService = mock(EventService.class);
    private final EventRanker eventRanker = mock(EventRanker.class);
    private final DiscoverService service = new DiscoverService(eventService, eventRanker);

    @Test
    void soonestKeepsTheDatabasePagingAndDoesNotRank() {
        Pageable pageable = PageRequest.of(2, 10, ORDER_BY_START);
        Page<EventSummary> page = new PageImpl<>(List.of(summary(1)), pageable, 21);
        when(eventService.findUpcoming(CATEGORY, CITY, FROM, TO, AREA, SEARCH, pageable)).thenReturn(page);

        Page<EventSummary> result = service.findUpcoming(USER_ID, EventSort.SOONEST, CATEGORY, CITY, FROM, TO, AREA,
                SEARCH, pageable);

        assertThat((Object) result).isSameAs(page);
        verifyNoInteractions(eventRanker);
    }

    @Test
    void forYouRanksTheFirstTwoHundredMatchesAndPagesTheRankedList() {
        List<EventSummary> candidates = List.of(summary(1), summary(2), summary(3), summary(4), summary(5));
        when(eventService.findUpcoming(CATEGORY, CITY, FROM, TO, AREA, SEARCH, CANDIDATES))
                .thenReturn(new PageImpl<>(candidates));
        when(eventRanker.rank(USER_ID, candidates)).thenReturn(List.of(
                ranked(4, true), ranked(2, false), ranked(5, false), ranked(1, false), ranked(3, false)));

        Page<EventSummary> first = forYou(PageRequest.of(0, 2, ORDER_BY_START));
        Page<EventSummary> second = forYou(PageRequest.of(1, 2, ORDER_BY_START));
        Page<EventSummary> third = forYou(PageRequest.of(2, 2, ORDER_BY_START));

        assertThat(first.getContent()).containsExactly(summary(4, true), summary(2));
        assertThat(second.getContent()).containsExactly(summary(5), summary(1));
        assertThat(third.getContent()).containsExactly(summary(3));
        assertThat(first.getTotalElements()).isEqualTo(5L);
        assertThat(first.getTotalPages()).isEqualTo(3);
        assertThat(first.isLast()).isFalse();
        assertThat(second.isLast()).isFalse();
        assertThat(third.isLast()).isTrue();
        verify(eventService, times(3)).findUpcoming(CATEGORY, CITY, FROM, TO, AREA, SEARCH, CANDIDATES);
    }

    @Test
    void returnsAnEmptyLastPageBeyondTheRankedEvents() {
        List<EventSummary> candidates = List.of(summary(1), summary(2), summary(3));
        when(eventService.findUpcoming(CATEGORY, CITY, FROM, TO, AREA, SEARCH, CANDIDATES))
                .thenReturn(new PageImpl<>(candidates));
        when(eventRanker.rank(USER_ID, candidates))
                .thenReturn(List.of(ranked(3, false), ranked(2, false), ranked(1, false)));

        Page<EventSummary> beyond = forYou(PageRequest.of(5, 2, ORDER_BY_START));

        assertThat(beyond.getContent()).isEmpty();
        assertThat(beyond.isLast()).isTrue();
        assertThat(beyond.getTotalElements()).isEqualTo(3L);
    }

    @Test
    void forYouWithoutMatchesIsAnEmptyLastPage() {
        when(eventService.findUpcoming(CATEGORY, CITY, FROM, TO, AREA, SEARCH, CANDIDATES))
                .thenReturn(new PageImpl<>(List.of()));

        Page<EventSummary> result = forYou(PageRequest.of(0, 10, ORDER_BY_START));

        assertThat(result.getContent()).isEmpty();
        assertThat(result.getTotalElements()).isEqualTo(0L);
        assertThat(result.isLast()).isTrue();
    }

    private Page<EventSummary> forYou(Pageable pageable) {
        return service.findUpcoming(USER_ID, EventSort.FOR_YOU, CATEGORY, CITY, FROM, TO, AREA, SEARCH, pageable);
    }

    private static RankedEvent ranked(long id, boolean forYou) {
        return new RankedEvent(summary(id), 0, forYou);
    }

    private static EventSummary summary(long id) {
        return summary(id, false);
    }

    private static EventSummary summary(long id, boolean forYou) {
        Instant start = Instant.parse("2030-06-01T10:00:00Z");
        return new EventSummary(id, "Event " + id, EventCategory.TECH, start, start.plusSeconds(3600), CITY,
                "Main square", 46.77, 23.59, "https://example.test/" + id + ".png", 50, 4, "Ana", forYou);
    }
}