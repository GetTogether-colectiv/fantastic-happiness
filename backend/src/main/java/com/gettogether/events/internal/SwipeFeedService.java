package com.gettogether.events.internal;

import com.gettogether.events.EventQuery;
import com.gettogether.events.EventRanker;
import com.gettogether.events.EventSort;
import com.gettogether.events.EventSummary;
import com.gettogether.events.EventTime;
import com.gettogether.events.EventsApi;
import com.gettogether.participation.ParticipationApi;
import com.gettogether.participation.ParticipationStatus;
import com.gettogether.shared.BadRequestException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
class SwipeFeedService {

    /** Extra candidates loaded per batch when hiding busy events, so the deck still fills up. */
    static final int EXTRA_CANDIDATES = 100;
    /** Bounds the work of one request when the user is busy during many upcoming events. */
    static final int MAX_BATCHES = 10;

    private final EventsApi eventsApi;
    private final ParticipationApi participationApi;
    private final EventAvailability availability;
    private final EventRanker eventRanker;

    SwipeFeedService(EventsApi eventsApi, ParticipationApi participationApi, EventAvailability availability,
                     EventRanker eventRanker) {
        this.eventsApi = eventsApi;
        this.participationApi = participationApi;
        this.availability = availability;
        this.eventRanker = eventRanker;
    }

    SwipeFeedResponse findFeed(Long userId, EventQuery query, int size, boolean onlyAvailable,
                               boolean hideJoined) {
        if (query.when() == EventTime.PAST || query.when() == EventTime.ALL) {
            throw new BadRequestException("The swipe feed only shows events that have not ended");
        }

        Set<Long> joinedIds = Set.copyOf(participationApi.listEventsFor(userId, ParticipationStatus.GOING));
        Set<Long> excludedIds = new HashSet<>(participationApi.listEventsFor(userId, ParticipationStatus.NOT_INTERESTED));
        if (hideJoined) {
            excludedIds.addAll(joinedIds);
        }
        if (query.sort() == EventSort.FOR_YOU) {
            return findRankedFeed(userId, query, size, onlyAvailable, excludedIds, joinedIds);
        }

        List<EventSummary> visible = new ArrayList<>();
        int hidden = 0;
        boolean calendarUnavailable = false;
        // A batch that leaves the deck short was entirely checked, so the next one starts after it.
        for (int batch = 0; batch < MAX_BATCHES && visible.size() < size; batch++) {
            int wanted = size - visible.size();
            int batchSize = onlyAvailable ? (int) Math.min((long) wanted + EXTRA_CANDIDATES, Integer.MAX_VALUE) : wanted;
            List<EventSummary> candidates = eventsApi.findUpcoming(Set.copyOf(excludedIds), query, batchSize);
            EventAvailability.Result result = availability.filter(userId, onlyAvailable, candidates, wanted);
            visible.addAll(result.visible());
            hidden += result.hiddenCount();
            calendarUnavailable |= result.calendarUnavailable();
            if (candidates.size() < batchSize) {
                break;
            }
            candidates.forEach(event -> excludedIds.add(event.id()));
        }
        return new SwipeFeedResponse(List.copyOf(visible), hidden, calendarUnavailable,
                joinedAmong(visible, joinedIds));
    }

    private SwipeFeedResponse findRankedFeed(Long userId, EventQuery query, int size, boolean onlyAvailable,
                                             Set<Long> excludedIds, Set<Long> joinedIds) {
        List<EventSummary> candidates = eventsApi.findUpcoming(Set.copyOf(excludedIds), query, Integer.MAX_VALUE);
        List<EventSummary> ranked = eventRanker.rank(userId, candidates).stream()
                .map(EventMapper::toSummary)
                .toList();
        EventAvailability.Result result = availability.filter(userId, onlyAvailable, ranked, size);
        return new SwipeFeedResponse(result.visible(), result.hiddenCount(), result.calendarUnavailable(),
                joinedAmong(result.visible(), joinedIds));
    }

    private static List<Long> joinedAmong(List<EventSummary> events, Set<Long> joinedIds) {
        return events.stream().map(EventSummary::id).filter(joinedIds::contains).toList();
    }
}
