package com.gettogether.recap.internal;

import com.gettogether.events.EventSummary;
import com.gettogether.shared.EventCategory;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Chooses the few events the model gets to see, so the prompt stays small and the choice is repeatable. */
final class WrappedEventPicker {

    static final int MAX_EVENTS = 6;
    private static final int FROM_FAVORITE_CATEGORY = 3;
    private static final int BEST_RATED = 2;

    private WrappedEventPicker() {
    }

    static List<EventSummary> pick(List<EventSummary> events, Map<Long, Integer> ratings, EventCategory favorite) {
        Comparator<EventSummary> mostRecent = Comparator.comparing(EventSummary::startsAt).reversed();
        Map<Long, EventSummary> picked = new LinkedHashMap<>();
        events.stream()
                .filter(event -> event.category() == favorite)
                .sorted(mostRecent)
                .limit(FROM_FAVORITE_CATEGORY)
                .forEach(event -> picked.putIfAbsent(event.id(), event));
        events.stream()
                .filter(event -> ratings.containsKey(event.id()))
                .sorted(Comparator.<EventSummary>comparingInt(event -> ratings.get(event.id())).reversed()
                        .thenComparing(mostRecent))
                .limit(BEST_RATED)
                .forEach(event -> picked.putIfAbsent(event.id(), event));
        events.stream()
                .sorted(mostRecent)
                .forEach(event -> picked.putIfAbsent(event.id(), event));
        return picked.values().stream().limit(MAX_EVENTS).toList();
    }
}
