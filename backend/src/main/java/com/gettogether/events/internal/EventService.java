package com.gettogether.events.internal;

import com.gettogether.events.EventQuery;
import com.gettogether.events.EventStatus;
import com.gettogether.events.EventSummary;
import com.gettogether.users.UserSummary;
import com.gettogether.users.UsersApi;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
class EventService {

    static final int MIN_SEARCH_LENGTH = 2;

    private final EventRepository eventRepository;
    private final UsersApi usersApi;

    EventService(EventRepository eventRepository, UsersApi usersApi) {
        this.eventRepository = eventRepository;
        this.usersApi = usersApi;
    }

    Page<EventSummary> find(Collection<Long> excludedIds, EventQuery query, MapArea area, Pageable pageable) {
        query.requireValid();
        Specification<Event> filters = Specification.allOf(
                EventSpecifications.matching(query, Instant.now()),
                searchFilter(query.q()),
                EventSpecifications.excludingIds(excludedIds),
                EventSpecifications.insideArea(area),
                EventSpecifications.orderedBy(query.sort(), query.direction(), query.latitude(), query.longitude()));
        Page<Event> events = eventRepository.findAll(filters, pageable);
        return events.map(summarizer(events.getContent()));
    }

    List<EventSummary> findAll(Collection<Long> excludedIds, EventQuery query, MapArea area) {
        query.requireValid();
        Specification<Event> filters = Specification.allOf(
                EventSpecifications.matching(query, Instant.now()),
                searchFilter(query.q()),
                EventSpecifications.excludingIds(excludedIds),
                EventSpecifications.insideArea(area),
                EventSpecifications.orderedBy(query.sort(), query.direction(), query.latitude(), query.longitude()));
        List<Event> events = eventRepository.findAll(filters);
        return events.stream().map(summarizer(events)).toList();
    }

    List<EventSummary> findByIds(Collection<Long> ids) {
        List<Event> events = eventRepository.findAllById(ids).stream()
                .filter(event -> event.getStatus() == EventStatus.PUBLISHED)
                .toList();
        return events.stream().map(summarizer(events)).toList();
    }

    List<EventSummary> findMatchingByIds(Collection<Long> ids, EventQuery query, boolean notEndedOnly) {
        if (ids.isEmpty()) {
            return List.of();
        }
        Specification<Event> filters = Specification.allOf(
                (event, criteria, builder) -> event.get("id").in(ids),
                EventSpecifications.matching(query, Instant.now(), notEndedOnly),
                searchFilter(query.q()));
        List<Event> events = eventRepository.findAll(filters);
        return events.stream().map(summarizer(events)).toList();
    }

    List<EventSummary> findUpcoming(Collection<Long> excludedIds, EventQuery query, int limit) {
        query.requireValid();
        Specification<Event> filters = Specification.allOf(
                EventSpecifications.matching(query, Instant.now()),
                searchFilter(query.q()),
                EventSpecifications.excludingIds(excludedIds),
                EventSpecifications.orderedBy(query.sort(), query.direction(), query.latitude(), query.longitude()));
        List<Event> events = eventRepository.findAll(filters, PageRequest.of(0, limit)).getContent();
        return events.stream().map(summarizer(events)).toList();
    }

    List<String> findCities(boolean upcoming) {
        return upcoming ? eventRepository.findCitiesWithEventsStartingAfter(Instant.now()) : eventRepository.findCities();
    }

    /** A search shorter than {@link #MIN_SEARCH_LENGTH} characters, once trimmed, does not filter anything. */
    private Specification<Event> searchFilter(String search) {
        String text = search == null ? "" : search.trim();
        if (text.length() < MIN_SEARCH_LENGTH) {
            return Specification.unrestricted();
        }
        return EventSpecifications.matchingText(text, usersApi.findIdsByNameContaining(text));
    }

    /** Looks up the organizer names of the whole list at once, not once per event. */
    private Function<Event, EventSummary> summarizer(List<Event> events) {
        Map<Long, String> organizerNames = usersApi.findByIds(
                        events.stream().map(Event::getOrganizerId).distinct().toList()).stream()
                .collect(Collectors.toMap(UserSummary::id, UserSummary::displayName));
        return event -> EventMapper.toSummary(event, organizerNames.get(event.getOrganizerId()));
    }
}
