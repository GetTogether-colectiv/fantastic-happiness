package com.gettogether.recommendation.internal;

import com.gettogether.shared.EventCategory;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;

class EventScorer {

    private static final int CATEGORY_POINTS = 3;
    private static final int FRIENDS_POINTS = 2;
    private static final int SOON_POINTS = 1;
    private static final Duration SOON_WINDOW = Duration.ofDays(3);

    private final Set<EventCategory> preferredCategories = EnumSet.noneOf(EventCategory.class);
    private final Set<Long> friendsGoingEventIds;
    private final Instant now;
    private final Instant soonLimit;

    EventScorer(Set<EventCategory> preferredCategories, Set<Long> friendsGoingEventIds, Instant now) {
        this.preferredCategories.addAll(preferredCategories);
        this.friendsGoingEventIds = friendsGoingEventIds;
        this.now = now;
        this.soonLimit = now.plus(SOON_WINDOW);
    }

    boolean matchesCategory(EventCategory category) {
        return preferredCategories.contains(category);
    }

    int score(Long eventId, EventCategory category, Instant startsAt) {
        int score = 0;
        if (matchesCategory(category)) {
            score += CATEGORY_POINTS;
        }
        if (friendsGoingEventIds.contains(eventId)) {
            score += FRIENDS_POINTS;
        }
        if (startsSoon(startsAt)) {
            score += SOON_POINTS;
        }
        return score;
    }

    private boolean startsSoon(Instant startsAt) {
        return !startsAt.isBefore(now) && !startsAt.isAfter(soonLimit);
    }
}