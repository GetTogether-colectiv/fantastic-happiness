package com.gettogether.events;

import com.gettogether.shared.EventCategory;

import java.time.Instant;

public record EventSummary(
        Long id,
        String title,
        EventCategory category,
        Instant startsAt,
        Instant endsAt,
        String city,
        String locationName,
        Double latitude,
        Double longitude,
        String imageUrl,
        Integer capacity,
        Integer goingCount,
        String organizerName,
        boolean forYou,
        int similarUsersGoing) {

    public EventSummary(Long id, String title, EventCategory category, Instant startsAt, Instant endsAt, String city,
                        String locationName, Double latitude, Double longitude, String imageUrl, Integer capacity,
                        Integer goingCount, String organizerName, boolean forYou) {
        this(id, title, category, startsAt, endsAt, city, locationName, latitude, longitude, imageUrl, capacity,
                goingCount, organizerName, forYou, 0);
    }

    public EventSummary(Long id, String title, EventCategory category, Instant startsAt, Instant endsAt, String city,
                        String locationName, Double latitude, Double longitude, String imageUrl, Integer capacity,
                        Integer goingCount, String organizerName) {
        this(id, title, category, startsAt, endsAt, city, locationName, latitude, longitude, imageUrl, capacity,
                goingCount, organizerName, false, 0);
    }
}
