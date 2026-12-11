package com.gettogether.events.internal;

import com.gettogether.calendar.AvailabilityFilter;
import com.gettogether.calendar.CalendarApi;
import com.gettogether.calendar.TimeRange;
import com.gettogether.events.EventSummary;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Hides events that overlap the user's busy time, when they asked for it and have a connected calendar. */
@Component
class EventAvailability {

    private final CalendarApi calendarApi;

    EventAvailability(CalendarApi calendarApi) {
        this.calendarApi = calendarApi;
    }

    Result filter(Long userId, boolean onlyAvailable, List<EventSummary> candidates) {
        return filter(userId, onlyAvailable, candidates, Integer.MAX_VALUE);
    }

    /**
     * Keeps candidates in order until {@code limit} are kept. Only hidden events met before the limit was
     * reached are counted, so the count matches what the user would have seen.
     */
    Result filter(Long userId, boolean onlyAvailable, List<EventSummary> candidates, int limit) {
        if (!onlyAvailable || candidates.isEmpty() || !calendarApi.isConnected(userId)) {
            return new Result(candidates.stream().limit(limit).toList(), 0, false);
        }

        AvailabilityFilter available = calendarApi.availabilityFilter(userId, earliestStart(candidates),
                latestEnd(candidates));
        List<EventSummary> visible = new ArrayList<>();
        int hidden = 0;
        for (EventSummary event : candidates) {
            if (visible.size() == limit) {
                break;
            }
            if (available.test(new TimeRange(event.startsAt(), event.endsAt()))) {
                visible.add(event);
            } else {
                hidden++;
            }
        }
        return new Result(List.copyOf(visible), hidden, available.unavailable());
    }

    private static Instant earliestStart(List<EventSummary> events) {
        return events.stream().map(EventSummary::startsAt).filter(Objects::nonNull)
                .min(Instant::compareTo).orElse(null);
    }

    private static Instant latestEnd(List<EventSummary> events) {
        return events.stream().map(event -> event.endsAt() != null ? event.endsAt() : event.startsAt())
                .filter(Objects::nonNull).max(Instant::compareTo).orElse(null);
    }

    /** @param calendarUnavailable true when Google could not be read and nothing was filtered */
    record Result(List<EventSummary> visible, int hiddenCount, boolean calendarUnavailable) {
    }
}
