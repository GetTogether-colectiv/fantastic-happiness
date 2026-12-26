package com.gettogether.social.internal;

import com.gettogether.events.EventQuery;
import com.gettogether.events.EventTime;
import com.gettogether.users.CurrentUserProvider;
import com.gettogether.users.UserSummary;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
class FriendsGoingController {

    private static final int DEFAULT_EVENTS_SIZE = 10;
    private static final int MAX_EVENTS_SIZE = 50;

    private final FriendsGoingService friendsGoingService;
    private final CurrentUserProvider currentUserProvider;

    FriendsGoingController(FriendsGoingService friendsGoingService, CurrentUserProvider currentUserProvider) {
        this.friendsGoingService = friendsGoingService;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping("/events/{id}/friends-going")
    @Operation(summary = "Friends of the current user who are going to the event, sorted by name")
    List<UserSummary> findFriendsGoing(@PathVariable Long id) {
        return friendsGoingService.findFriendsGoing(currentUserProvider.currentUserId(), id);
    }

    @GetMapping("/me/friends-events")
    @Operation(summary = "Filtered events friends are going to, most friends first",
            description = "Omit when to include ongoing and future events. Sort and direction do not affect ordering.")
    List<FriendsEvent> findFriendsEvents(
            @ParameterObject @Valid EventQuery query,
            // EventQuery defaults to UPCOMING, so retain whether the caller supplied it explicitly.
            @Parameter(hidden = true) @RequestParam(required = false) EventTime when,
            @RequestParam(defaultValue = "false") boolean onlyAvailable,
            @Parameter(description = "Maximum number of events, between 1 and " + MAX_EVENTS_SIZE)
            @RequestParam(defaultValue = "" + DEFAULT_EVENTS_SIZE) int size,
            @Parameter(description = "Leave out the events the caller has joined")
            @RequestParam(defaultValue = "true") boolean hideJoined) {
        return friendsGoingService.findFriendsEvents(currentUserProvider.currentUserId(),
                Math.clamp(size, 1, MAX_EVENTS_SIZE), hideJoined, query, when == null, onlyAvailable);
    }
}
