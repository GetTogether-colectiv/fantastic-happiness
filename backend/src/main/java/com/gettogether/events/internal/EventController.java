package com.gettogether.events.internal;

import com.gettogether.shared.EventCategory;
import com.gettogether.events.EventDetails;
import com.gettogether.events.EventSummary;
import com.gettogether.shared.NotFoundException;
import com.gettogether.shared.PageResponse;
import com.gettogether.users.CurrentUserProvider;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

@RestController
@RequestMapping("/events")
class EventController {

    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 200;
    private static final Sort ORDER_BY_START = Sort.by("startsAt", "id");

    private final EventRepository eventRepository;
    private final DiscoverService discoverService;
    private final CurrentUserProvider currentUserProvider;

    EventController(EventRepository eventRepository, DiscoverService discoverService,
                    CurrentUserProvider currentUserProvider) {
        this.eventRepository = eventRepository;
        this.discoverService = discoverService;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping
    @Operation(summary = "List upcoming events, the ones that suit the current user best first or the soonest first, "
            + "optionally filtered by category, city, dates, map area and a search text. Events that already ended "
            + "are left out")
    PageResponse<EventSummary> findAll(
            @RequestParam(required = false) EventCategory category,
            @RequestParam(required = false) String city,
            @Parameter(description = "Only events starting at or after this instant (ISO-8601)")
            @RequestParam(required = false) Instant from,
            @Parameter(description = "Only events starting at or before this instant (ISO-8601)")
            @RequestParam(required = false) Instant to,
            @ParameterObject @Valid MapArea area,
            @Parameter(description = "Search text: events whose title, description or organizer name contains it, "
                    + "ignoring case. Ignored when shorter than 2 characters after trimming")
            @RequestParam(required = false) String q,
            @Parameter(description = "forYou (default) puts the events that suit the current user best first, "
                    + "ranking the first " + DiscoverService.CANDIDATE_LIMIT + " matches by start time. soonest "
                    + "orders every match by start time")
            @RequestParam(defaultValue = "forYou") String sort,
            @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "Page size, between 1 and " + MAX_PAGE_SIZE)
            @RequestParam(defaultValue = "" + DEFAULT_PAGE_SIZE) int size) {
        EventSort eventSort = EventSort.fromParameter(sort);
        PageRequest pageRequest = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE), ORDER_BY_START);
        return PageResponse.from(discoverService.findUpcoming(currentUserProvider.currentUserId(), eventSort,
                category, city, from, to, area, q, pageRequest));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get the full details of an event")
    EventDetails findById(@PathVariable Long id) {
        return eventRepository.findById(id)
                .map(EventMapper::toDetails)
                .orElseThrow(() -> new NotFoundException("Event " + id + " not found"));
    }
}