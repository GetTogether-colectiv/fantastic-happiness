package com.gettogether.events.internal;

import com.gettogether.events.EventQuery;
import com.gettogether.events.EventStatus;
import com.gettogether.events.EventDetails;
import com.gettogether.events.EventSummary;
import com.gettogether.shared.NotFoundException;
import com.gettogether.users.CurrentUserProvider;
import com.gettogether.users.UsersApi;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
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
    private final DiscoverService discoverService;
    private final EventAvailability availability;
    private final CurrentUserProvider currentUserProvider;
    private final UsersApi usersApi;

    EventController(EventRepository eventRepository, EventService eventService, DiscoverService discoverService,
                    EventAvailability availability, CurrentUserProvider currentUserProvider,
                    UsersApi usersApi) {
        this.eventRepository = eventRepository;
        this.eventService = eventService;
        this.discoverService = discoverService;
        this.availability = availability;
        this.currentUserProvider = currentUserProvider;
        this.usersApi = usersApi;
    }

    @GetMapping
    @Operation(summary = "List events, optionally filtered by search text, categories, city, time, dates, free "
            + "spots, distance and map area, in the order asked for (soonest first by default, or the events that "
            + "suit the current user best first with sort=FOR_YOU)")
    EventPageResponse findAll(
            @ParameterObject @Valid EventQuery query,
            @ParameterObject @Valid MapArea area,
            @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "Page size, between 1 and " + MAX_PAGE_SIZE)
            @RequestParam(defaultValue = "" + DEFAULT_PAGE_SIZE) int size,
            @Parameter(description = "Hide events that overlap the caller's busy calendar time. "
                    + "Ignored when no calendar is connected")
            @RequestParam(defaultValue = "false") boolean onlyAvailable,
            @Parameter(description = "Leave out the events the caller has joined")
            @RequestParam(defaultValue = "true") boolean hideJoined) {
        PageRequest pageRequest = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE));
        Page<EventSummary> events = discoverService.find(currentUserProvider.currentUserId(), query, area,
                hideJoined, pageRequest);
        EventAvailability.Result result =
                availability.filter(currentUserProvider.currentUserId(), onlyAvailable, events.getContent());
        return new EventPageResponse(result.visible(), events.getNumber(), events.getTotalPages(), events.isLast(),
                result.hiddenCount(), result.calendarUnavailable());
    }

    @GetMapping("/cities")
    @Operation(summary = "The cities that have events, alphabetically")
    List<String> findCities(
            @Parameter(description = "When true, only the cities with events that have not started yet")
            @RequestParam(defaultValue = "false") boolean upcoming) {
        return eventService.findCities(upcoming);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get the full details of an event")
    EventDetails findById(@PathVariable Long id) {
        Long userId = currentUserProvider.currentUserId();
        return eventRepository.findById(id)
                .filter(event -> event.getStatus() == EventStatus.PUBLISHED
                        || event.getOrganizerId().equals(userId)
                        || usersApi.isAdmin(userId))
                .map(EventMapper::toDetails)
                .orElseThrow(() -> new NotFoundException("Event " + id + " not found"));
    }
}
