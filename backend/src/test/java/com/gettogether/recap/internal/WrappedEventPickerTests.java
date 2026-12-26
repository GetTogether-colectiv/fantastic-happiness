package com.gettogether.recap.internal;

import com.gettogether.events.EventSummary;
import com.gettogether.shared.EventCategory;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class WrappedEventPickerTests {

    private static final Instant START = Instant.parse("2026-03-01T18:00:00Z");

    @Test
    void picksFavoriteCategoryThenBestRatedThenMostRecentUpToTheLimit() {
        List<EventSummary> events = new ArrayList<>();
        for (long id = 1; id <= 10; id++) {
            events.add(event(id, id <= 5 ? EventCategory.MUSIC : EventCategory.FOOD, START.plusSeconds(id * 86_400)));
        }

        List<EventSummary> picked = WrappedEventPicker.pick(events, Map.of(6L, 5, 7L, 4), EventCategory.MUSIC);

        assertThat(picked).extracting(EventSummary::id).containsExactly(5L, 4L, 3L, 6L, 7L, 10L);
    }

    @Test
    void neverReturnsMoreThanTheLimit() {
        List<EventSummary> events = new ArrayList<>();
        for (long id = 1; id <= 20; id++) {
            events.add(event(id, EventCategory.MUSIC, START.plusSeconds(id)));
        }

        assertThat(WrappedEventPicker.pick(events, Map.of(), EventCategory.MUSIC))
                .hasSize(WrappedEventPicker.MAX_EVENTS);
    }

    private static EventSummary event(long id, EventCategory category, Instant startsAt) {
        return new EventSummary(id, "Event " + id, category, startsAt, startsAt.plusSeconds(7200), "Cluj-Napoca", "Venue",
                46.77, 23.59, null, null, 0, "Organizer");
    }
}
