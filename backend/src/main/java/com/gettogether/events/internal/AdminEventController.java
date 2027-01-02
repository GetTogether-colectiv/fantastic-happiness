package com.gettogether.events.internal;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** The security configuration lets only admins reach anything under /admin. */
@RestController
@RequestMapping("/admin/events")
class AdminEventController {

    private final EventReviewService reviewService;

    AdminEventController(EventReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @GetMapping("/review")
    @Operation(summary = "Events waiting for an admin's decision, longest waiting first")
    List<ReviewItem> queue() {
        return reviewService.queue();
    }

    @PostMapping("/{id}/approve")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Publish a queued event")
    void approve(@PathVariable Long id, @Valid @RequestBody ReviewDecision decision) {
        reviewService.approveByAdmin(id, decision.revision());
    }

    @PostMapping("/{id}/reject")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Reject a queued event, optionally telling its organizer why")
    void reject(@PathVariable Long id, @Valid @RequestBody ReviewDecision decision) {
        reviewService.rejectByAdmin(id, decision.revision(), decision.reason());
    }
}
