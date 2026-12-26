package com.gettogether.events.internal;

import com.gettogether.events.EventDetails;
import com.gettogether.events.EventQuery;
import com.gettogether.events.EventStatus;
import com.gettogether.events.EventSummary;
import com.gettogether.events.EventsApi;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
class EventsApiImpl implements EventsApi {

    private final EventRepository eventRepository;
    private final EventService eventService;
    private final EventAvailability availability;

    EventsApiImpl(EventRepository eventRepository, EventService eventService, EventAvailability availability) {
        this.eventRepository = eventRepository;
        this.eventService = eventService;
        this.availability = availability;
    }

    @Override
    public Optional<EventDetails> findById(Long id) {
        return eventRepository.findById(id)
                .filter(event -> event.getStatus() == EventStatus.PUBLISHED)
                .map(EventMapper::toDetails);
    }

    @Override
    public List<EventSummary> findByIds(Collection<Long> ids) {
        return eventService.findByIds(ids);
    }

    @Override
    public List<EventSummary> findMatchingByIds(Collection<Long> ids, EventQuery query, boolean notEndedOnly,
                                                Long userId, boolean onlyAvailable) {
        List<EventSummary> matches = eventService.findMatchingByIds(ids, query, notEndedOnly);
        return availability.filter(userId, onlyAvailable, matches).visible();
    }

    @Override
    public List<EventSummary> findUpcoming(Collection<Long> excludedIds, EventQuery query, int limit) {
        return eventService.findUpcoming(excludedIds, query, limit);
    }

    @Override
    public boolean exists(Long id) {
        return eventRepository.existsByIdAndStatus(id, EventStatus.PUBLISHED);
    }

    @Override
    public Map<Long, String> findDescriptions(Collection<Long> ids) {
        return eventRepository.findAllById(ids).stream()
                .filter(event -> event.getStatus() == EventStatus.PUBLISHED && event.getDescription() != null)
                .collect(Collectors.toMap(Event::getId, Event::getDescription));
    }

    @Override
    public List<EventDetails> findEndedBetween(Instant from, Instant to) {
        return eventRepository.findByStatusAndEndsAtBetween(EventStatus.PUBLISHED, from, to).stream()
                .map(EventMapper::toDetails)
                .toList();
    }
}
