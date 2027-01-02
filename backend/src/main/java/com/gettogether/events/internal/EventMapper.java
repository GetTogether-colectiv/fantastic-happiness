package com.gettogether.events.internal;

import com.gettogether.events.EventDetails;
import com.gettogether.events.EventSummary;
import com.gettogether.events.RankedEvent;

final class EventMapper {

    private EventMapper() {
    }

    static EventSummary toSummary(Event event, String organizerName) {
        return new EventSummary(
                event.getId(),
                event.getTitle(),
                event.getCategory(),
                event.getStartsAt(),
                event.getEndsAt(),
                event.getCity(),
                event.getLocationName(),
                event.getLatitude(),
                event.getLongitude(),
                event.getImageUrl(),
                event.getCapacity(),
                event.getGoingCount(),
                organizerName,
                false,
                0);
    }

    static EventSummary toSummary(RankedEvent ranked) {
        EventSummary event = ranked.event();
        return new EventSummary(
                event.id(),
                event.title(),
                event.category(),
                event.startsAt(),
                event.endsAt(),
                event.city(),
                event.locationName(),
                event.latitude(),
                event.longitude(),
                event.imageUrl(),
                event.capacity(),
                event.goingCount(),
                event.organizerName(),
                ranked.forYou(),
                ranked.similarUsersGoing());
    }

    static EventDetails toDetails(Event event) {
        return new EventDetails(
                event.getId(),
                event.getTitle(),
                event.getDescription(),
                event.getCategory(),
                event.getStartsAt(),
                event.getEndsAt(),
                event.getCity(),
                event.getLocationName(),
                event.getLatitude(),
                event.getLongitude(),
                event.getImageUrl(),
                event.getTicketUrl(),
                event.getCapacity(),
                event.getOrganizerId(),
                event.getCreatedAt(),
                event.getStatus(),
                event.getRejectionReason());
    }
}
