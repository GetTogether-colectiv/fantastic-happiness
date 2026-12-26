package com.gettogether.events.internal;

import com.gettogether.events.EventStatus;

import java.time.Instant;

record OrganizedEvent(
        Long id,
        String title,
        Instant startsAt,
        String city,
        String imageUrl,
        EventStatus status,
        String rejectionReason) {

    static OrganizedEvent from(Event event) {
        return new OrganizedEvent(event.getId(), event.getTitle(), event.getStartsAt(), event.getCity(),
                event.getImageUrl(), event.getStatus(), event.getRejectionReason());
    }
}
