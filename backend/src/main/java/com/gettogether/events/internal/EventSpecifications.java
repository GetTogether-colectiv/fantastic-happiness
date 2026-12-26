package com.gettogether.events.internal;

import com.gettogether.events.EventQuery;
import com.gettogether.events.EventSort;
import com.gettogether.events.EventStatus;
import com.gettogether.events.EventTime;
import com.gettogether.events.SortDirection;
import com.gettogether.shared.EventCategory;
import com.gettogether.shared.LikePattern;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

final class EventSpecifications {

    private static final double EARTH_RADIUS_KM = 6371.0;
    private static final double KM_PER_DEGREE = 111.195;
    private static final double MAX_LATITUDE = 90.0;
    private static final double MAX_LONGITUDE = 180.0;
    private static final char LIKE_ESCAPE = '\\';

    private EventSpecifications() {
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

    /** Every filter of the query, without the sorting. */
    static Specification<Event> matching(EventQuery query, Instant now) {
        return matching(query, now, false);
    }

    static Specification<Event> matching(EventQuery query, Instant now, boolean notEndedOnly) {
        Specification<Event> time = notEndedOnly
                ? (event, criteria, builder) -> builder.greaterThan(event.get("endsAt"), now)
                : happening(query.when(), now);
        return Specification.allOf(
                published(),
                time,
                inCategories(query.categories()),
                inCity(query.city()),
                startsBetween(query.from(), query.to()),
                hasFreeSpots(query.hasFreeSpots()),
                withinRadius(query.latitude(), query.longitude(), query.radiusKm()));
    }

    static Specification<Event> published() {
        return (event, query, builder) -> builder.equal(event.get("status"), EventStatus.PUBLISHED);
    }

    static Specification<Event> happening(EventTime when, Instant now) {
        return (event, query, builder) -> switch (when) {
            case UPCOMING -> builder.greaterThan(event.get("startsAt"), now);
            case HAPPENING_NOW -> builder.and(
                    builder.lessThanOrEqualTo(event.get("startsAt"), now),
                    builder.greaterThanOrEqualTo(event.get("endsAt"), now));
            case PAST -> builder.lessThan(event.get("endsAt"), now);
            case ALL -> null;
        };
    }

    static Specification<Event> inCategories(Collection<EventCategory> categories) {
        return categories.isEmpty() ? Specification.unrestricted()
                : (event, query, builder) -> event.get("category").in(categories);
    }

    static Specification<Event> inCity(String city) {
        return city == null ? Specification.unrestricted()
                : (event, query, builder) -> builder.equal(builder.lower(event.get("city")), city.toLowerCase());
    }

    static Specification<Event> startsBetween(Instant from, Instant to) {
        List<Specification<Event>> filters = new ArrayList<>();
        if (from != null) {
            filters.add((event, query, builder) -> builder.greaterThanOrEqualTo(event.get("startsAt"), from));
        }
        if (to != null) {
            filters.add((event, query, builder) -> builder.lessThanOrEqualTo(event.get("startsAt"), to));
        }
        return Specification.allOf(filters);
    }

    /** Events without a capacity never fill up, so they always have free spots. */
    static Specification<Event> hasFreeSpots(Boolean wanted) {
        if (wanted == null || !wanted) {
            return Specification.unrestricted();
        }
        return (event, query, builder) -> builder.or(
                builder.isNull(event.get("capacity")),
                builder.lessThan(event.<Integer>get("goingCount"), event.<Integer>get("capacity")));
    }

    /**
     * Events at most radiusKm from the point. A bounding box lets the database discard far events cheaply before
     * the exact distance is computed. Events without coordinates never match.
     */
    static Specification<Event> withinRadius(Double latitude, Double longitude, Double radiusKm) {
        if (latitude == null || longitude == null || radiusKm == null) {
            return Specification.unrestricted();
        }
        double latitudeDelta = radiusKm / KM_PER_DEGREE;
        double longitudeDelta = radiusKm / (KM_PER_DEGREE * Math.cos(Math.toRadians(latitude)));
        return (event, query, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(builder.between(event.get("latitude"),
                    Math.max(latitude - latitudeDelta, -MAX_LATITUDE), Math.min(latitude + latitudeDelta, MAX_LATITUDE)));
            boolean longitudeIsBounded = Double.isFinite(longitudeDelta)
                    && Math.abs(latitude) + latitudeDelta < MAX_LATITUDE
                    && Math.abs(longitude) + longitudeDelta < MAX_LONGITUDE;
            if (longitudeIsBounded) {
                predicates.add(builder.between(event.get("longitude"),
                        longitude - longitudeDelta, longitude + longitudeDelta));
            }
            predicates.add(builder.lessThanOrEqualTo(distanceKm(event, builder, latitude, longitude), radiusKm));
            return builder.and(predicates.toArray(Predicate[]::new));
        };
    }

    /**
     * Orders by the chosen sort, events without a value last, ties broken by id so pages never repeat or skip
     * an event. Ordering is set on the query itself; Spring Data drops it for the count query.
     */
    static Specification<Event> orderedBy(EventSort sort, SortDirection direction, Double latitude, Double longitude) {
        SortDirection effective = sort == EventSort.FOR_YOU ? SortDirection.ASC : direction;
        return (event, query, builder) -> {
            if (Long.class.equals(query.getResultType()) || long.class.equals(query.getResultType())) {
                return null;
            }
            Expression<? extends Comparable<?>> key = sortKey(sort, event, builder, latitude, longitude);
            List<Order> orders = new ArrayList<>();
            if (isNullable(sort)) {
                orders.add(builder.asc(builder.<Integer>selectCase().when(builder.isNull(key), 1).otherwise(0)));
            }
            orders.add(effective == SortDirection.ASC ? builder.asc(key) : builder.desc(key));
            orders.add(builder.asc(event.get("id")));
            query.orderBy(orders);
            return null;
        };
    }

    private static boolean isNullable(EventSort sort) {
        return sort != EventSort.STARTS_AT && sort != EventSort.FOR_YOU;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Expression<? extends Comparable<?>> sortKey(EventSort sort, Root<Event> event,
                                                              CriteriaBuilder builder, Double latitude,
                                                              Double longitude) {
        return switch (sort) {
            case STARTS_AT, FOR_YOU -> event.<Instant>get("startsAt");
            case PUBLISHED -> event.<Instant>get("createdAt");
            case PARTICIPANTS -> event.<Integer>get("goingCount");
            case FILL_RATE -> (Expression) builder.selectCase()
                    .when(builder.greaterThan(event.<Integer>get("capacity"), 0),
                            builder.quot(builder.toDouble(event.<Integer>get("goingCount")),
                                    event.<Integer>get("capacity")))
                    .otherwise(builder.nullLiteral(Double.class));
            case DISTANCE -> distanceKm(event, builder, latitude, longitude);
        };
    }

    /** Great-circle distance in kilometres; null when the event has no coordinates. */
    private static Expression<Double> distanceKm(Root<Event> event, CriteriaBuilder builder, double latitude,
                                                 double longitude) {
        Expression<Double> eventLatitude = radians(builder, event.<Double>get("latitude"));
        Expression<Double> eventLongitude = radians(builder, event.<Double>get("longitude"));
        double userLatitude = Math.toRadians(latitude);
        double userLongitude = Math.toRadians(longitude);

        Expression<Double> cosine = builder.sum(
                builder.prod(Math.sin(userLatitude), builder.function("sin", Double.class, eventLatitude)),
                builder.prod(
                        builder.prod(Math.cos(userLatitude), builder.function("cos", Double.class, eventLatitude)),
                        builder.function("cos", Double.class, builder.diff(eventLongitude, userLongitude))));
        Expression<Double> clamped = builder.function("least", Double.class,
                builder.literal(1.0), builder.function("greatest", Double.class, builder.literal(-1.0), cosine));
        Expression<Double> distance = builder.prod(EARTH_RADIUS_KM, builder.function("acos", Double.class, clamped));
        // least/greatest ignore nulls in the database, so an event without coordinates must be guarded explicitly
        return builder.<Double>selectCase()
                .when(builder.and(builder.isNotNull(event.get("latitude")), builder.isNotNull(event.get("longitude"))),
                        distance)
                .otherwise(builder.nullLiteral(Double.class));
    }

    private static Expression<Double> radians(CriteriaBuilder builder, Expression<Double> degrees) {
        return builder.function("radians", Double.class, degrees);
    }
}
