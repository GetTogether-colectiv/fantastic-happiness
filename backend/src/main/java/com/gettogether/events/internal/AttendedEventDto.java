package com.gettogether.events.internal;

import com.gettogether.events.EventSummary;
import com.gettogether.shared.EventCategory;

import java.time.Instant;

/**
 * An event the current user went to, with just what the coverage map needs. Coordinates may be null.
 */
record AttendedEventDto(
        Long id,
        String title,
        EventCategory category,
        Instant startsAt,
        Double latitude,
        Double longitude) {

    static AttendedEventDto from(EventSummary event) {
        return new AttendedEventDto(
                event.id(),
                event.title(),
                event.category(),
                event.startsAt(),
                event.latitude(),
                event.longitude());
    }
}
