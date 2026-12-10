package com.gettogether.recap.internal;

import com.gettogether.events.EventSummary;
import com.gettogether.participation.ParticipationStatus;
import com.gettogether.recap.internal.RecapStats.CategoryStat;
import com.gettogether.recap.internal.RecapStats.LocationStat;
import com.gettogether.shared.EventCategory;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Pure calculation: no database and no Spring, so it can be unit tested with hand-made events. */
final class StatsCalculator {

    // Event times are stored in UTC; weekdays and hours are counted in the local time of the app's cities.
    static final ZoneId EVENTS_TIME_ZONE = ZoneId.of("Europe/Bucharest");
    private static final int RATING_DECIMALS = 1;

    private StatsCalculator() {
    }

    static RecapStats calculate(List<EventSummary> attendedEvents, Map<Long, Integer> ratings,
            Map<ParticipationStatus, Long> swipeCounts, FriendsAtEvents friends) {
        Map<EventCategory, List<EventSummary>> byCategory = groupByPopularity(attendedEvents, EventSummary::category);
        Map<DayOfWeek, List<EventSummary>> byWeekday = groupByPopularity(attendedEvents,
                event -> event.startsAt().atZone(EVENTS_TIME_ZONE).getDayOfWeek());
        Map<String, List<EventSummary>> byLocation = groupByPopularity(attendedEvents, EventSummary::locationName);

        Map<EventCategory, Long> categoryCounts = new LinkedHashMap<>();
        byCategory.forEach((category, events) -> categoryCounts.put(category, (long) events.size()));

        return new RecapStats(
                attendedEvents.size(),
                hoursSpent(attendedEvents),
                categoryCounts,
                first(byCategory, (category, events) -> new CategoryStat(category, events.size())),
                first(byWeekday, (weekday, events) -> weekday),
                first(byLocation, (location, events) -> new LocationStat(location, events.size())),
                averageRating(ratings),
                friends.buddy(),
                friends.eventsWithFriends(),
                rightSwipePercent(swipeCounts));
    }

    private static long hoursSpent(List<EventSummary> events) {
        Duration total = events.stream()
                .map(event -> Duration.between(event.startsAt(), event.endsAt()))
                .reduce(Duration.ZERO, Duration::plus);
        return Math.round(total.toMinutes() / 60.0);
    }

    /**
     * Groups the events by the key, most events first. Ties are broken by the most recent event, so a habit
     * the user has now beats one from long ago.
     */
    private static <K> Map<K, List<EventSummary>> groupByPopularity(List<EventSummary> events,
            Function<EventSummary, K> key) {
        Comparator<Map.Entry<K, List<EventSummary>>> mostEventsFirst =
                Comparator.<Map.Entry<K, List<EventSummary>>>comparingInt(entry -> entry.getValue().size())
                        .thenComparing(entry -> latestStart(entry.getValue()))
                        .reversed();
        return events.stream()
                .collect(Collectors.groupingBy(key))
                .entrySet().stream()
                .sorted(mostEventsFirst)
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (a, b) -> a, LinkedHashMap::new));
    }

    private static Instant latestStart(List<EventSummary> events) {
        return events.stream().map(EventSummary::startsAt).max(Comparator.naturalOrder()).orElseThrow();
    }

    /** The most popular entry turned into a result, or {@code null} when there are no events. */
    private static <K, R> R first(Map<K, List<EventSummary>> grouped,
            BiFunction<K, List<EventSummary>, R> toResult) {
        return grouped.entrySet().stream()
                .findFirst()
                .map(entry -> toResult.apply(entry.getKey(), entry.getValue()))
                .orElse(null);
    }

    private static BigDecimal averageRating(Map<Long, Integer> ratings) {
        if (ratings.isEmpty()) {
            return null;
        }
        int sum = ratings.values().stream().mapToInt(Integer::intValue).sum();
        return BigDecimal.valueOf(sum).divide(BigDecimal.valueOf(ratings.size()), RATING_DECIMALS, RoundingMode.HALF_UP);
    }

    private static Integer rightSwipePercent(Map<ParticipationStatus, Long> swipeCounts) {
        long total = swipeCounts.values().stream().mapToLong(Long::longValue).sum();
        if (total == 0) {
            return null;
        }
        long rightSwipes = swipeCounts.getOrDefault(ParticipationStatus.GOING, 0L);
        return Math.toIntExact(Math.round(rightSwipes * 100.0 / total));
    }
}
