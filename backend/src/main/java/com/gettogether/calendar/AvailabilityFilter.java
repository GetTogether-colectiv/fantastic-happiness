package com.gettogether.calendar;

import java.util.List;
import java.util.function.Predicate;

/**
 * Accepts time ranges that overlap none of the busy slots it was built from.
 *
 * @param unavailable true when the calendar could not be read, so the filter accepts everything
 */
public record AvailabilityFilter(List<BusySlot> busySlots, boolean unavailable) implements Predicate<TimeRange> {

    public AvailabilityFilter {
        busySlots = List.copyOf(busySlots);
    }

    public static AvailabilityFilter acceptAll() {
        return new AvailabilityFilter(List.of(), false);
    }

    public static AvailabilityFilter calendarUnavailable() {
        return new AvailabilityFilter(List.of(), true);
    }

    /** Ranges without a start or end cannot be checked and are accepted. */
    @Override
    public boolean test(TimeRange range) {
        if (range.start() == null || range.end() == null) {
            return true;
        }
        return busySlots.stream().noneMatch(busy ->
                range.start().isBefore(busy.end()) && range.end().isAfter(busy.start()));
    }
}
