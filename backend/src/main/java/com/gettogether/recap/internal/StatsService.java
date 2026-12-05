package com.gettogether.recap.internal;

import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
class StatsService {

    static final int MIN_EVENTS_TO_UNLOCK = 3;

    private final RecapDataLoader dataLoader;
    private final EventBuddyFinder buddyFinder;

    StatsService(RecapDataLoader dataLoader, EventBuddyFinder buddyFinder) {
        this.dataLoader = dataLoader;
        this.buddyFinder = buddyFinder;
    }

    StatsResponse statsFor(Long userId) {
        RecapData data = dataLoader.load(userId, Instant.now());
        if (data.attendedEvents().size() < MIN_EVENTS_TO_UNLOCK) {
            return new StatsResponse.Locked(data.attendedEvents().size());
        }

        EventBuddy buddy = buddyFinder.find(userId, data.attendedEvents()).orElse(null);
        RecapStats stats = StatsCalculator.calculate(data.attendedEvents(), data.ratings(), data.swipeCounts(), buddy);
        return new StatsResponse.Unlocked(
                TitleBadges.pick(data.attendedEvents(), stats),
                stats.eventsAttended(),
                stats.hoursSpent(),
                stats.favoriteCategory(),
                stats.favoriteWeekday(),
                stats.topLocation(),
                stats.averageRating(),
                stats.buddy(),
                stats.rightSwipePercent(),
                stats.categoryCounts());
    }
}
