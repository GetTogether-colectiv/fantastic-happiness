package com.gettogether.events.internal;

import com.gettogether.shared.EventCategory;
import com.gettogether.events.EventSummary;
import com.gettogether.participation.ParticipationApi;
import com.gettogether.users.UserSummary;
import com.gettogether.users.UsersApi;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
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

    private static final int NOBODY_GOING = 0;
    private static final Sort FEED_ORDER = Sort.by("startsAt", "id");

    private final EventRepository eventRepository;
    private final ParticipationApi participationApi;
    private final UsersApi usersApi;

    EventService(EventRepository eventRepository, ParticipationApi participationApi, UsersApi usersApi) {
        this.eventRepository = eventRepository;
        this.participationApi = participationApi;
        this.usersApi = usersApi;
    }

    Page<EventSummary> findUpcoming(EventCategory category, String city, Instant from, Instant to, MapArea area,
                                    String search, Pageable pageable) {
        Specification<Event> filters = Specification.allOf(
                EventSpecifications.notEndedBefore(Instant.now()),
                EventSpecifications.matching(category, city, from, to),
                EventSpecifications.insideArea(area),
                searchFilter(search));
        Page<Event> events = eventRepository.findAll(filters, pageable);
        return events.map(summarizer(events.getContent()));
    }

    List<EventSummary> findByIds(Collection<Long> ids) {
        List<Event> events = eventRepository.findAllById(ids);
        return events.stream().map(summarizer(events)).toList();
    }

    List<EventSummary> findUpcoming(Collection<Long> excludedIds, int limit) {
        Specification<Event> filters = Specification.allOf(
                EventSpecifications.startsAfter(Instant.now()),
                EventSpecifications.excludingIds(excludedIds));
        List<Event> events = eventRepository.findAll(filters, PageRequest.of(0, limit, FEED_ORDER)).getContent();
        return events.stream().map(summarizer(events)).toList();
    }

    /** A search shorter than {@link #MIN_SEARCH_LENGTH} characters, once trimmed, does not filter anything. */
    private Specification<Event> searchFilter(String search) {
        String text = search == null ? "" : search.trim();
        if (text.length() < MIN_SEARCH_LENGTH) {
            return Specification.unrestricted();
        }
        return EventSpecifications.matchingText(text, usersApi.findIdsByNameContaining(text));
    }

    /** Looks up the going counts and the organizer names of the whole list at once, not once per event. */
    private Function<Event, EventSummary> summarizer(List<Event> events) {
        Map<Long, Integer> goingCounts = participationApi.countGoingByEventIds(events.stream().map(Event::getId).toList());
        Map<Long, String> organizerNames = usersApi.findByIds(
                        events.stream().map(Event::getOrganizerId).distinct().toList()).stream()
                .collect(Collectors.toMap(UserSummary::id, UserSummary::displayName));
        return event -> EventMapper.toSummary(event, goingCounts.getOrDefault(event.getId(), NOBODY_GOING),
                organizerNames.get(event.getOrganizerId()));
    }
}
