package com.gettogether.recommendation.internal;

import com.gettogether.events.EventRanker;
import com.gettogether.events.EventSummary;
import com.gettogether.events.RankedEvent;
import com.gettogether.participation.ParticipationApi;
import com.gettogether.social.SocialApi;
import com.gettogether.users.UsersApi;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

@Service
class SimpleScoringRecommender implements EventRanker {

    private static final Comparator<RankedEvent> BEST_FIRST = Comparator
            .comparingInt((RankedEvent ranked) -> ranked.score()).reversed()
            .thenComparing(ranked -> ranked.event().startsAt())
            .thenComparing(ranked -> ranked.event().id());

    private final UsersApi usersApi;
    private final SocialApi socialApi;
    private final ParticipationApi participationApi;

    SimpleScoringRecommender(UsersApi usersApi, SocialApi socialApi, ParticipationApi participationApi) {
        this.usersApi = usersApi;
        this.socialApi = socialApi;
        this.participationApi = participationApi;
    }

    @Override
    public List<RankedEvent> rank(Long userId, List<EventSummary> events) {
        return rank(userId, events, Instant.now());
    }

    List<RankedEvent> rank(Long userId, List<EventSummary> events, Instant now) {
        if (events.isEmpty()) {
            return List.of();
        }
        EventScorer scorer = new EventScorer(usersApi.preferredCategories(userId), friendsGoingEventIds(userId), now);
        return events.stream()
                .map(event -> new RankedEvent(
                        event,
                        scorer.score(event.id(), event.category(), event.startsAt()),
                        scorer.matchesCategory(event.category())))
                .sorted(BEST_FIRST)
                .toList();
    }

    private Set<Long> friendsGoingEventIds(Long userId) {
        return participationApi.goingEventIdsOf(socialApi.friendIds(userId)).keySet();
    }
}