package com.gettogether.events.internal;

import com.gettogether.events.EventDetails;
import com.gettogether.events.EventQuery;
import com.gettogether.events.EventSummary;
import com.gettogether.events.EventsApi;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Service
class EventsApiImpl implements EventsApi {

    private final EventRepository eventRepository;
    private final EventService eventService;

    EventsApiImpl(EventRepository eventRepository, EventService eventService) {
        this.eventRepository = eventRepository;
        this.eventService = eventService;
    }

    @Override
    public Optional<EventDetails> findById(Long id) {
        return eventRepository.findById(id).map(EventMapper::toDetails);
    }

    @Override
    public List<EventSummary> findByIds(Collection<Long> ids) {
        return eventService.findByIds(ids);
    }

    @Override
    public List<EventSummary> findUpcoming(Collection<Long> excludedIds, EventQuery query, int limit) {
        return eventService.findUpcoming(excludedIds, query, limit);
    }

    @Override
    public boolean exists(Long id) {
        return eventRepository.existsById(id);
    }

    @Override
    public List<EventDetails> findEndedBetween(Instant from, Instant to) {
        return eventRepository.findByEndsAtBetween(from, to).stream().map(EventMapper::toDetails).toList();
    }
}
