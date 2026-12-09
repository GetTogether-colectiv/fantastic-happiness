package com.gettogether.events.internal;

import com.gettogether.events.EventQuery;
import com.gettogether.events.EventTime;
import com.gettogether.events.EventsApi;
import com.gettogether.participation.ParticipationApi;
import com.gettogether.participation.ParticipationStatus;
import com.gettogether.shared.BadRequestException;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.Set;

@Service
class SwipeFeedService {

    /** Extra candidates loaded when hiding busy events, so the deck still fills up. */
    static final int EXTRA_CANDIDATES = 100;

    private final EventsApi eventsApi;
    private final ParticipationApi participationApi;
    private final EventAvailability availability;

    SwipeFeedService(EventsApi eventsApi, ParticipationApi participationApi, EventAvailability availability) {
        this.eventsApi = eventsApi;
        this.participationApi = participationApi;
        this.availability = availability;
    }

    SwipeFeedResponse findFeed(Long userId, EventQuery query, int size, boolean onlyAvailable) {
        if (query.when() == EventTime.PAST || query.when() == EventTime.ALL) {
            throw new BadRequestException("The swipe feed only shows events that have not ended");
        }

        Set<Long> excludedIds = new HashSet<>(participationApi.listEventsFor(userId, ParticipationStatus.GOING));
        excludedIds.addAll(participationApi.listEventsFor(userId, ParticipationStatus.NOT_INTERESTED));
        int candidates = onlyAvailable ? (int) Math.min((long) size + EXTRA_CANDIDATES, Integer.MAX_VALUE) : size;
        EventAvailability.Result result = availability.filter(userId, onlyAvailable,
                eventsApi.findUpcoming(excludedIds, query, candidates), size);
        return new SwipeFeedResponse(result.visible(), result.hiddenCount(), result.calendarUnavailable());
    }
}
