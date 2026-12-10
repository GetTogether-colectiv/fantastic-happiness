package com.gettogether.recap.internal;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.gettogether.recap.internal.RecapStats.CategoryStat;
import com.gettogether.recap.internal.RecapStats.LocationStat;
import com.gettogether.shared.EventCategory;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.util.Map;

@JsonPropertyOrder({"unlocked", "philus", "animus", "eventsAttended"})
sealed interface StatsResponse {

    @JsonProperty
    boolean unlocked();

    int eventsAttended();

    record Locked(int eventsAttended) implements StatsResponse {

        @Override
        public boolean unlocked() {
            return false;
        }
    }

    record Unlocked(StatsTitle philus, StatsTitle animus, int eventsAttended, long hoursSpent, CategoryStat favoriteCategory,
            DayOfWeek favoriteWeekday, LocationStat topLocation, BigDecimal averageRating, EventBuddy buddy,
            Integer rightSwipePercent, Map<EventCategory, Long> categoryCounts) implements StatsResponse {

        @Override
        public boolean unlocked() {
            return true;
        }
    }
}
