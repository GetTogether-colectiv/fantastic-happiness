package com.gettogether.events.internal;

import com.gettogether.events.EventRanker;
import com.gettogether.events.EventSummary;
import com.gettogether.events.EventsApi;
import com.gettogether.participation.ParticipationApi;
import com.gettogether.participation.ParticipationStatus;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
class SwipeFeedService {

    static final int MIN_CANDIDATES = 100;

    private final EventsApi eventsApi;
    private final ParticipationApi participationApi;
    private final EventRanker eventRanker;

    SwipeFeedService(EventsApi eventsApi, ParticipationApi participationApi, EventRanker eventRanker) {
        this.eventsApi = eventsApi;
        this.participationApi = participationApi;
        this.eventRanker = eventRanker;
    }

    List<EventSummary> findFeed(Long userId, int size) {
        Set<Long> excludedIds = new HashSet<>(participationApi.listEventsFor(userId, ParticipationStatus.GOING));
        excludedIds.addAll(participationApi.listEventsFor(userId, ParticipationStatus.NOT_INTERESTED));
        List<EventSummary> candidates = eventsApi.findUpcoming(excludedIds, Math.max(size, MIN_CANDIDATES));
        return eventRanker.rank(userId, candidates).stream()
                .limit(size)
                .map(EventMapper::toSummary)
                .toList();
    }
}