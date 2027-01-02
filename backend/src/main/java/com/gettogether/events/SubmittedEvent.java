package com.gettogether.events;

import com.gettogether.shared.EventCategory;

import java.time.Instant;

/** What gets checked before an event is published. */
public record SubmittedEvent(
        Long id,
        int revision,
        String title,
        String description,
        EventCategory category,
        Instant startsAt,
        Instant endsAt,
        String city,
        String locationName,
        String imageUrl,
        String ticketUrl) {
}
