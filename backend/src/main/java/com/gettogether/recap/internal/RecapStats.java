package com.gettogether.recap.internal;

import com.gettogether.shared.EventCategory;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.util.Map;

/**
 * The calculated stats. A field is {@code null} when there is no data for it, so its tile can be hidden.
 *
 * @param categoryCounts    attended events per category, from most to least attended (ties: most recent first)
 * @param eventsWithFriends attended events where at least one friend was going too
 */
record RecapStats(
        int eventsAttended,
        long hoursSpent,
        Map<EventCategory, Long> categoryCounts,
        CategoryStat favoriteCategory,
        DayOfWeek favoriteWeekday,
        LocationStat topLocation,
        BigDecimal averageRating,
        EventBuddy buddy,
        int eventsWithFriends,
        Integer rightSwipePercent) {

    record CategoryStat(EventCategory category, long events) {
    }

    record LocationStat(String name, long visits) {
    }
}
