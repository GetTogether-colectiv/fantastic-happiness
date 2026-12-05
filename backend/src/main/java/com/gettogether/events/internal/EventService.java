package com.gettogether.events.internal;

import com.gettogether.events.EventQuery;
import com.gettogether.events.EventSummary;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

@Service
class EventService {

    private final EventRepository eventRepository;

    EventService(EventRepository eventRepository) {
        this.eventRepository = eventRepository;
    }

    Page<EventSummary> find(EventQuery query, MapArea area, Pageable pageable) {
        query.requireValid();
        Specification<Event> filters = Specification.allOf(
                EventSpecifications.matching(query, Instant.now()),
                EventSpecifications.insideArea(area),
                EventSpecifications.orderedBy(query.sort(), query.direction(), query.latitude(), query.longitude()));
        return eventRepository.findAll(filters, pageable).map(EventMapper::toSummary);
    }

    List<EventSummary> findByIds(Collection<Long> ids) {
        return eventRepository.findAllById(ids).stream().map(EventMapper::toSummary).toList();
    }

    List<EventSummary> findUpcoming(Collection<Long> excludedIds, EventQuery query, int limit) {
        query.requireValid();
        Specification<Event> filters = Specification.allOf(
                EventSpecifications.matching(query, Instant.now()),
                EventSpecifications.excludingIds(excludedIds),
                EventSpecifications.orderedBy(query.sort(), query.direction(), query.latitude(), query.longitude()));
        return eventRepository.findAll(filters, PageRequest.of(0, limit)).stream()
                .map(EventMapper::toSummary)
                .toList();
    }

    List<String> findCities() {
        return eventRepository.findCities();
    }
}
