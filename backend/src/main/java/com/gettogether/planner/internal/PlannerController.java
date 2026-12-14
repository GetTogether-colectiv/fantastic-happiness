package com.gettogether.planner.internal;

import com.gettogether.users.CurrentUserProvider;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@RestController
@RequestMapping("/planner")
class PlannerController {

    private final DayPlanner dayPlanner;
    private final CurrentUserProvider currentUserProvider;

    PlannerController(DayPlanner dayPlanner, CurrentUserProvider currentUserProvider) {
        this.dayPlanner = dayPlanner;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping
    @Operation(summary = "Plan a day in a city: the events the caller already joined plus the best suited events "
            + "that fit around them, with time to walk between stops, sorted by start time")
    DayPlanResponse plan(
            @RequestParam String city,
            @Parameter(description = "The day to plan (ISO date, Romanian time)")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @Parameter(description = "Start of the time window, HH:mm")
            @RequestParam(defaultValue = "10:00") @DateTimeFormat(pattern = "H:mm") LocalTime from,
            @Parameter(description = "End of the time window, HH:mm")
            @RequestParam(defaultValue = "23:00") @DateTimeFormat(pattern = "H:mm") LocalTime to,
            @Parameter(description = "Events not to suggest, such as the ones of a previous plan")
            @RequestParam(defaultValue = "") List<Long> exclude) {
        return new DayPlanResponse(
                dayPlanner.plan(currentUserProvider.currentUserId(), city, date, from, to, exclude));
    }
}
