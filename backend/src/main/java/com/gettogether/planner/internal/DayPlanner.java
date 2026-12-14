package com.gettogether.planner.internal;

import com.gettogether.calendar.AvailabilityFilter;
import com.gettogether.calendar.CalendarApi;
import com.gettogether.calendar.TimeRange;
import com.gettogether.events.EventQuery;
import com.gettogether.events.EventRanker;
import com.gettogether.events.EventSort;
import com.gettogether.events.EventSummary;
import com.gettogether.events.EventTime;
import com.gettogether.events.EventsApi;
import com.gettogether.events.RankedEvent;
import com.gettogether.participation.ParticipationApi;
import com.gettogether.participation.ParticipationStatus;
import com.gettogether.shared.BadRequestException;
import com.gettogether.shared.GeoUtils;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Builds a one-day itinerary: the events the user already joined stay, then the best ranked events are added
 * one by one while they leave enough time to walk from the previous stop and to the next one.
 */
@Service
class DayPlanner {

    static final ZoneId EVENTS_TIME_ZONE = ZoneId.of("Europe/Bucharest");

    private static final Comparator<EventSummary> BY_START =
            Comparator.comparing(EventSummary::startsAt).thenComparing(EventSummary::id);
    private static final Comparator<RankedEvent> BEST_FIRST =
            Comparator.comparingInt(RankedEvent::score).reversed();

    private final EventsApi eventsApi;
    private final ParticipationApi participationApi;
    private final EventRanker eventRanker;
    private final CalendarApi calendarApi;

    DayPlanner(EventsApi eventsApi, ParticipationApi participationApi, EventRanker eventRanker,
               CalendarApi calendarApi) {
        this.eventsApi = eventsApi;
        this.participationApi = participationApi;
        this.eventRanker = eventRanker;
        this.calendarApi = calendarApi;
    }

    List<PlannedStop> plan(Long userId, String city, LocalDate date, LocalTime windowStart, LocalTime windowEnd,
                           Collection<Long> excludeIds) {
        return plan(userId, city, date, windowStart, windowEnd, excludeIds, Instant.now());
    }

    List<PlannedStop> plan(Long userId, String city, LocalDate date, LocalTime windowStart, LocalTime windowEnd,
                           Collection<Long> excludeIds, Instant now) {
        if (city == null || city.isBlank()) {
            throw new BadRequestException("Choose a city to plan the day in");
        }
        if (!windowEnd.isAfter(windowStart)) {
            throw new BadRequestException("The time window must end after it starts");
        }
        if (date.isBefore(LocalDate.ofInstant(now, EVENTS_TIME_ZONE))) {
            throw new BadRequestException("Choose today or a later day");
        }
        Instant from = date.atTime(windowStart).atZone(EVENTS_TIME_ZONE).toInstant();
        Instant to = date.atTime(windowEnd).atZone(EVENTS_TIME_ZONE).toInstant();

        Set<Long> goingIds = Set.copyOf(participationApi.listEventsFor(userId, ParticipationStatus.GOING));
        Set<Long> skippedIds = new HashSet<>(excludeIds);
        skippedIds.addAll(goingIds);
        skippedIds.addAll(participationApi.listEventsFor(userId, ParticipationStatus.NOT_INTERESTED));

        List<EventSummary> chosen = new ArrayList<>(joinedEventsDuring(goingIds, city, from, to));
        List<EventSummary> candidates = eventsApi.findUpcoming(Set.copyOf(skippedIds), startingBetween(city, from, to),
                        Integer.MAX_VALUE).stream()
                .filter(event -> event.startsAt().isAfter(now) && !event.endsAt().isAfter(to) && hasFreeSpot(event))
                .toList();
        AvailabilityFilter available = availability(userId, candidates, from, to);

        eventRanker.rank(userId, candidates).stream()
                .sorted(BEST_FIRST)
                .map(RankedEvent::event)
                .filter(event -> available.test(new TimeRange(event.startsAt(), event.endsAt())))
                .forEach(event -> {
                    if (chosen.stream().allMatch(stop -> canAttendBoth(stop, event))) {
                        chosen.add(event);
                    }
                });

        chosen.sort(BY_START);
        return toStops(chosen, goingIds);
    }

    private List<EventSummary> joinedEventsDuring(Set<Long> goingIds, String city, Instant from, Instant to) {
        if (goingIds.isEmpty()) {
            return List.of();
        }
        return eventsApi.findByIds(goingIds).stream()
                .filter(event -> city.trim().equalsIgnoreCase(event.city()))
                .filter(event -> event.startsAt().isBefore(to) && event.endsAt().isAfter(from))
                .toList();
    }

    private static EventQuery startingBetween(String city, Instant from, Instant to) {
        return new EventQuery(null, null, city, EventTime.ALL, from, to, null, null, null, null, EventSort.STARTS_AT,
                null);
    }

    private static boolean hasFreeSpot(EventSummary event) {
        return event.capacity() == null || event.goingCount() == null || event.goingCount() < event.capacity();
    }

    private AvailabilityFilter availability(Long userId, List<EventSummary> candidates, Instant from, Instant to) {
        if (candidates.isEmpty() || !calendarApi.isConnected(userId)) {
            return AvailabilityFilter.acceptAll();
        }
        return calendarApi.availabilityFilter(userId, from, to);
    }

    /** True when one event ends early enough to walk to the other before it starts. */
    static boolean canAttendBoth(EventSummary one, EventSummary other) {
        EventSummary first = BY_START.compare(one, other) <= 0 ? one : other;
        EventSummary second = first == one ? other : one;
        return !first.endsAt().plus(walkingTime(first, second)).isAfter(second.startsAt());
    }

    private static Duration walkingTime(EventSummary from, EventSummary to) {
        Double km = distanceKm(from, to);
        return km == null ? Duration.ZERO : Duration.ofMinutes(GeoUtils.walkingMinutes(km));
    }

    private static Double distanceKm(EventSummary from, EventSummary to) {
        if (from.latitude() == null || from.longitude() == null || to.latitude() == null || to.longitude() == null) {
            return null;
        }
        return GeoUtils.haversineKm(from.latitude(), from.longitude(), to.latitude(), to.longitude());
    }

    private static List<PlannedStop> toStops(List<EventSummary> events, Set<Long> goingIds) {
        List<PlannedStop> stops = new ArrayList<>();
        EventSummary previous = null;
        for (EventSummary event : events) {
            Double km = previous == null ? null : distanceKm(previous, event);
            stops.add(new PlannedStop(event, goingIds.contains(event.id()),
                    km == null ? null : GeoUtils.walkingMinutes(km),
                    km == null ? null : Math.round(km * 100) / 100.0));
            previous = event;
        }
        return List.copyOf(stops);
    }
}
