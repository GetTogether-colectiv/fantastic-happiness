package com.gettogether.recap.internal;

import com.gettogether.users.CurrentUserProvider;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class MyStatsController {

    private final StatsService statsService;
    private final CurrentUserProvider currentUserProvider;

    MyStatsController(StatsService statsService, CurrentUserProvider currentUserProvider) {
        this.statsService = statsService;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping("/me/stats")
    StatsResponse getMyStats() {
        return statsService.statsFor(currentUserProvider.currentUserId());
    }
}
