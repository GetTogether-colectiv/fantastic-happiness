package com.gettogether.events.internal;

import com.gettogether.events.EventQuery;
import com.gettogether.events.EventDetails;
import com.gettogether.events.EventSummary;
import com.gettogether.shared.NotFoundException;
import com.gettogether.shared.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/events")
class EventController {

    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 200;

    private final EventRepository eventRepository;
    private final EventService eventService;

    EventController(EventRepository eventRepository, EventService eventService) {
        this.eventRepository = eventRepository;
        this.eventService = eventService;
    }

    @GetMapping
    @Operation(summary = "List events, optionally filtered by search text, categories, city, time, dates, free "
            + "spots, distance and map area, in the order asked for (soonest first by default)")
    PageResponse<EventSummary> findAll(
            @ParameterObject @Valid EventQuery query,
            @ParameterObject @Valid MapArea area,
            @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "Page size, between 1 and " + MAX_PAGE_SIZE)
            @RequestParam(defaultValue = "" + DEFAULT_PAGE_SIZE) int size) {
        PageRequest pageRequest = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE));
        return PageResponse.from(eventService.find(query, area, pageRequest));
    }

    @GetMapping("/cities")
    @Operation(summary = "The cities that have events, alphabetically")
    List<String> findCities() {
        return eventService.findCities();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get the full details of an event")
    EventDetails findById(@PathVariable Long id) {
        return eventRepository.findById(id)
                .map(EventMapper::toDetails)
                .orElseThrow(() -> new NotFoundException("Event " + id + " not found"));
    }
}
