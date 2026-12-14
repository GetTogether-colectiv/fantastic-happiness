package com.gettogether.recommendation.internal;

import com.gettogether.events.EventRanker;
import com.gettogether.events.EventSummary;
import com.gettogether.events.RankedEvent;
import com.gettogether.participation.CategorySwipeCounts;
import com.gettogether.participation.ParticipationApi;
import com.gettogether.shared.EventCategory;
import com.gettogether.social.SocialApi;
import com.gettogether.users.UsersApi;
import jakarta.annotation.PreDestroy;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The default ranker, combining explicit preferences, swipe history and similar users. */
@Primary
@Service
class CollaborativeRecommender implements EventRanker {

    private static final Comparator<RankedEvent> BEST_FIRST = Comparator
            .comparingInt(RankedEvent::score).reversed()
            .thenComparing(ranked -> ranked.event().startsAt())
            .thenComparing(ranked -> ranked.event().id());

    private final UsersApi usersApi;
    private final SocialApi socialApi;
    private final ParticipationApi participationApi;
    private final ExecutorService signalExecutor = Executors.newVirtualThreadPerTaskExecutor();

    CollaborativeRecommender(UsersApi usersApi, SocialApi socialApi, ParticipationApi participationApi) {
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
        UserSignals signals = loadSignals(userId);
        EventScorer base = new EventScorer(signals.preferredCategories(), signals.friendsGoingEventIds(), now);
        SkippedCategoryPenalty penalty = new SkippedCategoryPenalty(signals.preferredCategories(), signals.swipes());
        SimilarUsersBonus bonus = new SimilarUsersBonus(signals.similarUsersGoingByEvent());

        return events.stream()
                .map(event -> new RankedEvent(
                        event,
                        base.score(event.id(), event.category(), event.startsAt())
                                + penalty.score(event.category())
                                + bonus.score(event.id()),
                        base.matchesCategory(event.category()),
                        bonus.similarUsersGoing(event.id())))
                .sorted(BEST_FIRST)
                .toList();
    }

    private UserSignals loadSignals(Long userId) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            return new UserSignals(
                    usersApi.preferredCategories(userId),
                    friendsGoingEventIds(userId),
                    participationApi.swipeCountsByCategory(userId),
                    similarUsersGoingByEvent(userId));
        }
        CompletableFuture<Set<EventCategory>> preferences = CompletableFuture.supplyAsync(
                () -> usersApi.preferredCategories(userId), signalExecutor);
        CompletableFuture<Set<Long>> friendsGoing = CompletableFuture.supplyAsync(
                () -> friendsGoingEventIds(userId), signalExecutor);
        CompletableFuture<Map<EventCategory, CategorySwipeCounts>> swipes = CompletableFuture.supplyAsync(
                () -> participationApi.swipeCountsByCategory(userId), signalExecutor);
        CompletableFuture<Map<Long, List<Long>>> similarUsersGoing = CompletableFuture.supplyAsync(
                () -> similarUsersGoingByEvent(userId), signalExecutor);
        return new UserSignals(preferences.join(), friendsGoing.join(), swipes.join(), similarUsersGoing.join());
    }

    @PreDestroy
    void closeSignalExecutor() {
        signalExecutor.close();
    }

    private Set<Long> friendsGoingEventIds(Long userId) {
        List<Long> friendIds = socialApi.friendIds(userId);
        return friendIds.isEmpty() ? Set.of() : participationApi.goingEventIdsOf(friendIds).keySet();
    }

    private Map<Long, List<Long>> similarUsersGoingByEvent(Long userId) {
        List<Long> similarUserIds = participationApi.similarUserIds(userId);
        return similarUserIds.isEmpty() ? Map.of() : participationApi.goingEventIdsOf(similarUserIds);
    }

    private record UserSignals(
            Set<EventCategory> preferredCategories,
            Set<Long> friendsGoingEventIds,
            Map<EventCategory, CategorySwipeCounts> swipes,
            Map<Long, List<Long>> similarUsersGoingByEvent) {
    }
}
