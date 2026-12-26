package com.gettogether.events.internal;

import com.gettogether.events.EventDetails;
import com.gettogether.users.CurrentUserProvider;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/events")
class EventManagementController {

    private final EventManagementService managementService;
    private final CurrentUserProvider currentUserProvider;

    EventManagementController(EventManagementService managementService, CurrentUserProvider currentUserProvider) {
        this.managementService = managementService;
        this.currentUserProvider = currentUserProvider;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create an event organized by the current user")
    EventDetails createEvent(@Valid @RequestBody CreateEventRequest request) {
        return managementService.create(currentUserProvider.currentUserId(), request);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Edit an event. Only its organizer can do it")
    EventDetails updateEvent(@PathVariable Long id, @Valid @RequestBody CreateEventRequest request) {
        return managementService.update(id, currentUserProvider.currentUserId(), request);
    }

    @PutMapping(path = "/{id}/cover", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload or replace the cover photo (JPG, PNG or WebP). Only the organizer can do it")
    EventDetails uploadCover(@PathVariable Long id, @RequestPart("file") MultipartFile file) {
        return managementService.uploadCover(id, currentUserProvider.currentUserId(), file);
    }

    @DeleteMapping("/{id}/cover")
    @Operation(summary = "Remove the cover photo. Only the organizer can do it")
    EventDetails removeCover(@PathVariable Long id) {
        return managementService.removeCover(id, currentUserProvider.currentUserId());
    }
}
