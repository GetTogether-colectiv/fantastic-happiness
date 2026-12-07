package com.gettogether.recap.internal;

import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
class StatsService {

    static final int MIN_EVENTS_TO_UNLOCK = 3;

    private final RecapDataLoader dataLoader;
    private final FriendsAtEventsFinder friendsFinder;

    StatsService(RecapDataLoader dataLoader, FriendsAtEventsFinder friendsFinder) {
        this.dataLoader = dataLoader;
        this.friendsFinder = friendsFinder;
    }

    StatsResponse statsFor(Long userId) {
        RecapData data = dataLoader.load(userId, Instant.now());
        if (data.attendedEvents().size() < MIN_EVENTS_TO_UNLOCK) {
            return new StatsResponse.Locked(data.attendedEvents().size());
        }

        FriendsAtEvents friends = friendsFinder.find(userId, data.attendedEvents());
        RecapStats stats = StatsCalculator.calculate(data.attendedEvents(), data.ratings(), data.swipeCounts(), friends);
        return new StatsResponse.Unlocked(
                PhilusTitles.pick(stats),
                AnimusTitles.pick(data.attendedEvents(), stats),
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
