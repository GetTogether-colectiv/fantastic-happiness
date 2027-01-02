package com.gettogether.events;

/** An event became visible to everyone for the first time. */
public record EventPublished(Long eventId, String category, Long organizerId) {
}
