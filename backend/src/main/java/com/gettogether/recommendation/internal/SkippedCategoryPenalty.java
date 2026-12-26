package com.gettogether.recommendation.internal;

import com.gettogether.participation.CategorySwipeCounts;
import com.gettogether.shared.EventCategory;

import java.util.Map;
import java.util.Set;

/** Lowers categories repeatedly skipped by the user, unless recent joins reinforce an explicit preference. */
class SkippedCategoryPenalty {

    private static final int SWIPES_PER_POINT = 3;
    private static final int MAX_PENALTY = 3;

    private final Set<EventCategory> preferredCategories;
    private final Map<EventCategory, CategorySwipeCounts> swipeCounts;

    SkippedCategoryPenalty(Set<EventCategory> preferredCategories,
                           Map<EventCategory, CategorySwipeCounts> swipeCounts) {
        this.preferredCategories = preferredCategories;
        this.swipeCounts = swipeCounts;
    }

    int score(EventCategory category) {
        CategorySwipeCounts counts = swipeCounts.get(category);
        if (counts == null || preferredCategories.contains(category) && counts.going() > 0) {
            return 0;
        }
        return -Math.min(MAX_PENALTY, Math.toIntExact(counts.notInterested() / SWIPES_PER_POINT));
    }
}
