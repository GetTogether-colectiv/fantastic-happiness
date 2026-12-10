package com.gettogether.recap.internal;

import com.gettogether.events.EventSummary;
import com.gettogether.events.EventsApi;
import com.gettogether.participation.ParticipationApi;
import com.gettogether.participation.ParticipationStatus;
import com.gettogether.posts.PostsApi;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

@Component
class RecapDataLoader {

    private final ParticipationApi participationApi;
    private final EventsApi eventsApi;
    private final PostsApi postsApi;

    RecapDataLoader(ParticipationApi participationApi, EventsApi eventsApi, PostsApi postsApi) {
        this.participationApi = participationApi;
        this.eventsApi = eventsApi;
        this.postsApi = postsApi;
    }

    RecapData load(Long userId, Instant now) {
        List<Long> goingEventIds = participationApi.listEventsFor(userId, ParticipationStatus.GOING);
        List<EventSummary> attendedEvents = eventsApi.findByIds(goingEventIds).stream()
                .filter(event -> event.endsAt().isBefore(now))
                .toList();
        return new RecapData(attendedEvents, postsApi.ratingsBy(userId), participationApi.countByStatus(userId));
    }
}
