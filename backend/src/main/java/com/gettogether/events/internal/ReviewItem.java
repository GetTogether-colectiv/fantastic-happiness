package com.gettogether.events.internal;

import com.gettogether.shared.EventCategory;

import java.time.Instant;

record ReviewItem(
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
        String ticketUrl,
        String organizerName,
        String reason,
        Instant flaggedAt) {

    static ReviewItem from(Event event, String organizerName) {
        return new ReviewItem(event.getId(), event.getRevision(), event.getTitle(), event.getDescription(),
                event.getCategory(), event.getStartsAt(), event.getEndsAt(), event.getCity(), event.getLocationName(),
                event.getImageUrl(), event.getTicketUrl(), organizerName, event.getReviewReason(), event.getFlaggedAt());
    }
}
