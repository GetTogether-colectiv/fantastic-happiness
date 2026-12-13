package com.gettogether.events.internal;

import com.gettogether.participation.EventJoined;
import com.gettogether.participation.EventLeft;
import com.gettogether.participation.ParticipationApi;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
class GoingCountSynchronizer {

    private static final int NOBODY_GOING = 0;

    private final EventRepository eventRepository;
    private final ParticipationApi participationApi;

    GoingCountSynchronizer(EventRepository eventRepository, ParticipationApi participationApi) {
        this.eventRepository = eventRepository;
        this.participationApi = participationApi;
    }

    // Synchronous on purpose: the count changes in the transaction that changes the participation, so
    // lists, sorting and the join response never disagree. Recounting makes a repeated event harmless.
    @EventListener
    void onJoined(EventJoined joined) {
        synchronize(joined.eventId());
    }

    @EventListener
    void onLeft(EventLeft left) {
        synchronize(left.eventId());
    }

    private void synchronize(Long eventId) {
        int goingCount = participationApi.countGoingByEventIds(List.of(eventId)).getOrDefault(eventId, NOBODY_GOING);
        eventRepository.updateGoingCount(eventId, goingCount);
    }
}
