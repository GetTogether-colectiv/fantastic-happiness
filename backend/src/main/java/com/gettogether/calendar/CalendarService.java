package com.gettogether.calendar;

import com.gettogether.shared.BadRequestException;

import java.time.Instant;
import java.util.List;

public interface CalendarService {

    /**
     * Returns the user's primary-calendar busy intervals, sorted and clipped to [from, to).
     * The caller must supply a trusted GetTogether user ID. An empty list means the calendar was
     * checked successfully and is free in the requested window.
     *
     * @throws BadRequestException if the time window is empty or reversed
     * @throws CalendarAvailabilityException if availability could not be determined
     */
    List<BusySlot> busySlots(long userId, Instant from, Instant to);
}
