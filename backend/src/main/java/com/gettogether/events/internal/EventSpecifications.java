package com.gettogether.events.internal;

import com.gettogether.shared.EventCategory;
import com.gettogether.shared.LikePattern;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

final class EventSpecifications {

    private EventSpecifications() {
    }

    static Specification<Event> notEndedBefore(Instant moment) {
        return (event, query, builder) -> builder.greaterThanOrEqualTo(event.get("endsAt"), moment);
    }

    static Specification<Event> startsAfter(Instant moment) {
        return (event, query, builder) -> builder.greaterThan(event.get("startsAt"), moment);
    }

    static Specification<Event> excludingIds(Collection<Long> excludedIds) {
        return excludedIds.isEmpty() ? Specification.unrestricted()
                : (event, query, builder) -> event.get("id").in(excludedIds).not();
    }

    static Specification<Event> insideArea(MapArea area) {
        if (!area.isGiven()) {
            return Specification.unrestricted();
        }
        return (event, query, builder) -> builder.and(
                builder.between(event.get("latitude"), area.minLatitude(), area.maxLatitude()),
                builder.between(event.get("longitude"), area.minLongitude(), area.maxLongitude()));
    }

    /**
     * Events whose title or description contains the text, or that are organized by one of the given users,
     * ignoring case. {@code text} must already be trimmed. %, _ and \ in it are matched literally.
     */
    static Specification<Event> matchingText(String text, Collection<Long> organizerIds) {
        String pattern = "%" + LikePattern.escape(text.toLowerCase(Locale.ROOT)) + "%";
        return (event, query, builder) -> {
            List<Predicate> alternatives = new ArrayList<>();
            alternatives.add(builder.like(builder.lower(event.get("title")), pattern, LikePattern.ESCAPE));
            alternatives.add(builder.like(builder.lower(event.get("description")), pattern, LikePattern.ESCAPE));
            if (!organizerIds.isEmpty()) {
                alternatives.add(event.get("organizerId").in(organizerIds));
            }
            return builder.or(alternatives.toArray(Predicate[]::new));
        };
    }

    static Specification<Event> matching(EventCategory category, String city, Instant from, Instant to) {
        List<Specification<Event>> filters = new ArrayList<>();
        if (category != null) {
            filters.add((event, query, builder) -> builder.equal(event.get("category"), category));
        }
        if (city != null) {
            filters.add((event, query, builder) ->
                    builder.equal(builder.lower(event.get("city")), city.toLowerCase()));
        }
        if (from != null) {
            filters.add((event, query, builder) -> builder.greaterThanOrEqualTo(event.get("startsAt"), from));
        }
        if (to != null) {
            filters.add((event, query, builder) -> builder.lessThanOrEqualTo(event.get("startsAt"), to));
        }
        return Specification.allOf(filters);
    }
}
