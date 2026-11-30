package com.gettogether.notifications.internal;

import com.gettogether.events.EventCreated;
import com.gettogether.events.EventDetails;
import com.gettogether.events.EventsApi;
import com.gettogether.posts.PostCreated;
import com.gettogether.shared.EventCategory;
import com.gettogether.social.FriendRequestSent;
import com.gettogether.users.UserSummary;
import com.gettogether.users.UsersApi;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;

import static com.gettogether.notifications.internal.NotificationPayload.CATEGORY;
import static com.gettogether.notifications.internal.NotificationPayload.EVENT_ID;
import static com.gettogether.notifications.internal.NotificationPayload.EVENT_TITLE;
import static com.gettogether.notifications.internal.NotificationPayload.REQUESTER_ID;
import static com.gettogether.notifications.internal.NotificationPayload.REQUESTER_NAME;
import static com.gettogether.notifications.internal.NotificationPayload.REQUEST_ID;

@Component
class NotificationListeners {

    private final NotificationService notificationService;
    private final UsersApi usersApi;
    private final EventsApi eventsApi;

    NotificationListeners(NotificationService notificationService, UsersApi usersApi, EventsApi eventsApi) {
        this.notificationService = notificationService;
        this.usersApi = usersApi;
        this.eventsApi = eventsApi;
    }

    @ApplicationModuleListener
    void on(EventCreated event) {
        Optional<EventDetails> created = eventsApi.findById(event.eventId());
        if (created.isEmpty()) {
            return;
        }
        Map<String, Object> payload = Map.of(
                EVENT_ID, event.eventId(),
                EVENT_TITLE, created.get().title(),
                CATEGORY, event.category());
        usersApi.usersPreferring(EventCategory.valueOf(event.category())).stream()
                .filter(userId -> !userId.equals(event.organizerId()))
                .forEach(userId -> notificationService.create(userId, NotificationType.NEW_EVENT, payload));
    }

    @ApplicationModuleListener
    void on(FriendRequestSent request) {
        String requesterName = usersApi.findById(request.requesterId())
                .map(UserSummary::displayName)
                .orElse("Someone");
        notificationService.create(request.addresseeId(), NotificationType.FRIEND_REQUEST, Map.of(
                REQUEST_ID, request.requestId(),
                REQUESTER_ID, request.requesterId(),
                REQUESTER_NAME, requesterName));
    }

    @ApplicationModuleListener
    void on(PostCreated post) {
        notificationService.markRateEventRead(post.userId(), post.eventId());
    }
}
