package com.gettogether.events.internal;

import com.gettogether.events.EventQuery;
import com.gettogether.events.EventSummary;
import com.gettogether.events.EventTime;
import com.gettogether.events.EventsApi;
import com.gettogether.participation.ParticipationApi;
import com.gettogether.participation.ParticipationStatus;
import com.gettogether.shared.BadRequestException;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
class SwipeFeedService {

    private final EventsApi eventsApi;
    private final ParticipationApi participationApi;

    SwipeFeedService(EventsApi eventsApi, ParticipationApi participationApi) {
        this.eventsApi = eventsApi;
        this.participationApi = participationApi;
    }

    List<EventSummary> findFeed(Long userId, EventQuery query, int size) {
        if (query.when() == EventTime.PAST || query.when() == EventTime.ALL) {
            throw new BadRequestException("The swipe feed only shows events that have not ended");
        }

        Set<Long> excludedIds = new HashSet<>(participationApi.listEventsFor(userId, ParticipationStatus.GOING));
        excludedIds.addAll(participationApi.listEventsFor(userId, ParticipationStatus.NOT_INTERESTED));
        return eventsApi.findUpcoming(excludedIds, query, size);
    }
}
