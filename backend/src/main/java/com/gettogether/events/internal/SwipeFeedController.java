package com.gettogether.events.internal;

import com.gettogether.events.EventQuery;
import com.gettogether.users.CurrentUserProvider;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import io.swagger.v3.oas.annotations.Parameter;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/participation/feed")
class SwipeFeedController {

    private static final int DEFAULT_FEED_SIZE = 10;

    private final SwipeFeedService swipeFeedService;
    private final CurrentUserProvider currentUserProvider;

    SwipeFeedController(SwipeFeedService swipeFeedService, CurrentUserProvider currentUserProvider) {
        this.swipeFeedService = swipeFeedService;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping
    SwipeFeedResponse findFeed(@ParameterObject @Valid EventQuery query,
                               @RequestParam(defaultValue = "" + DEFAULT_FEED_SIZE) @Min(1) int size,
                               @RequestParam(defaultValue = "false") boolean onlyAvailable,
                               @Parameter(description = "Leave out the events the caller has joined")
                               @RequestParam(defaultValue = "true") boolean hideJoined) {
        return swipeFeedService.findFeed(currentUserProvider.currentUserId(), query, size, onlyAvailable,
                hideJoined);
    }
}
