package com.gettogether.calendar;

import java.time.Instant;

/** Availability checks other modules use to filter what a user can attend. */
public interface CalendarApi {

    boolean isConnected(Long userId);

    /**
     * Loads the user's busy slots for [from, to) once and returns a filter that accepts the time ranges
     * which overlap none of them. Never throws for calendar problems: without a connection, or when Google
     * fails, it returns a filter that accepts everything (the latter flagged as {@link AvailabilityFilter#unavailable()}).
     */
    AvailabilityFilter availabilityFilter(Long userId, Instant from, Instant to);
}
