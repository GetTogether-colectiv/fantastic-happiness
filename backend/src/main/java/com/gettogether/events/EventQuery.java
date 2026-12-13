package com.gettogether.events;

import com.gettogether.shared.BadRequestException;
import com.gettogether.shared.EventCategory;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public record EventQuery(
        @Parameter(description = "Words to look for in the title, description, city and location name")
        @Size(max = 100, message = "Search text can have at most 100 characters")
        String q,
        @Parameter(description = "Only events in one of these categories")
        List<EventCategory> categories,
        @Parameter(description = "Only events in this city (case-insensitive)")
        String city,
        @Parameter(description = "UPCOMING (default), HAPPENING_NOW, PAST or ALL")
        EventTime when,
        @Parameter(description = "Only events starting at or after this instant (ISO-8601)")
        Instant from,
        @Parameter(description = "Only events starting at or before this instant (ISO-8601)")
        Instant to,
        @Parameter(description = "When true, only events that still have room (events without capacity always do)")
        Boolean hasFreeSpots,
        @Parameter(description = "Where the user is. Needed for radiusKm and for sorting by DISTANCE")
        @DecimalMin(value = "-90", message = "Latitude must be between -90 and 90")
        @DecimalMax(value = "90", message = "Latitude must be between -90 and 90")
        Double latitude,
        @DecimalMin(value = "-180", message = "Longitude must be between -180 and 180")
        @DecimalMax(value = "180", message = "Longitude must be between -180 and 180")
        Double longitude,
        @Parameter(description = "Only events at most this many kilometres from latitude/longitude")
        @Positive(message = "Distance must be greater than zero")
        Double radiusKm,
        @Parameter(description = "STARTS_AT (default), FOR_YOU (the events that suit the current user best first), "
                + "DISTANCE, PUBLISHED, PARTICIPANTS or FILL_RATE")
        EventSort sort,
        @Parameter(description = "ASC or DESC. Defaults to what makes sense for the chosen sort. Ignored by FOR_YOU")
        SortDirection direction) {

    public EventQuery {
        q = q == null || q.isBlank() ? null : q.trim();
        categories = categories == null ? List.of() : categories.stream().filter(java.util.Objects::nonNull).toList();
        city = city == null || city.isBlank() ? null : city.trim();
        when = when == null ? EventTime.UPCOMING : when;
        sort = sort == null ? EventSort.STARTS_AT : sort;
        direction = direction == null ? sort.defaultDirection() : direction;
    }

    public static EventQuery all() {
        return new EventQuery(null, null, null, null, null, null, null, null, null, null, null, null);
    }

    public boolean hasLocation() {
        return latitude != null && longitude != null;
    }

    /** Rejects combinations that cannot be answered, such as a distance without knowing where the user is. */
    public void requireValid() {
        if ((latitude == null) != (longitude == null)) {
            throw new BadRequestException("Latitude and longitude must be given together");
        }
        if ((radiusKm != null || sort == EventSort.DISTANCE) && !hasLocation()) {
            throw new BadRequestException("Latitude and longitude are required to filter or sort by distance");
        }
    }
}
