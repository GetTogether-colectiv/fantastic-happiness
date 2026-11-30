package com.gettogether.notifications.internal;

import com.gettogether.users.CurrentUserProvider;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/notifications")
class NotificationController {

    private final NotificationService notificationService;
    private final CurrentUserProvider currentUserProvider;

    NotificationController(NotificationService notificationService, CurrentUserProvider currentUserProvider) {
        this.notificationService = notificationService;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping
    @Operation(summary = "List my notifications, newest first")
    List<NotificationDto> list(@RequestParam(defaultValue = "false") boolean unreadOnly) {
        return notificationService.list(currentUserProvider.currentUserId(), unreadOnly);
    }

    @GetMapping("/unread-count")
    @Operation(summary = "Count my unread notifications")
    UnreadCountResponse unreadCount() {
        return new UnreadCountResponse(notificationService.unreadCount(currentUserProvider.currentUserId()));
    }

    @PostMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Mark one of my notifications as read")
    void markRead(@PathVariable Long id) {
        notificationService.markRead(currentUserProvider.currentUserId(), id);
    }

    @PostMapping("/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Mark all my notifications as read")
    void markAllRead() {
        notificationService.markAllRead(currentUserProvider.currentUserId());
    }
}
