package com.gettogether.notifications.internal;

import com.gettogether.events.EventDetails;
import com.gettogether.events.EventsApi;
import com.gettogether.participation.ParticipationApi;
import com.gettogether.posts.PostsApi;
import com.gettogether.shared.NotFoundException;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.gettogether.notifications.internal.NotificationPayload.EVENT_ID;
import static com.gettogether.notifications.internal.NotificationPayload.EVENT_TITLE;

@Service
@Transactional
class NotificationService {

    private static final Duration REMINDER_WINDOW = Duration.ofHours(24);
    private static final Limit MAX_LISTED = Limit.of(200);

    private final NotificationRepository notificationRepository;
    private final EventsApi eventsApi;
    private final ParticipationApi participationApi;
    private final PostsApi postsApi;
    private final JsonMapper jsonMapper;
    private final TransactionTemplate transactions;
    private final NotificationPusher pusher;

    NotificationService(NotificationRepository notificationRepository, EventsApi eventsApi,
            ParticipationApi participationApi, PostsApi postsApi, JsonMapper jsonMapper,
            TransactionTemplate transactions, NotificationPusher pusher) {
        this.notificationRepository = notificationRepository;
        this.eventsApi = eventsApi;
        this.participationApi = participationApi;
        this.postsApi = postsApi;
        this.jsonMapper = jsonMapper;
        this.transactions = transactions;
        this.pusher = pusher;
    }

    void create(Long userId, NotificationType type, Map<String, Object> payload) {
        String json = jsonMapper.writeValueAsString(payload);
        if (notificationRepository.insertIfAbsent(userId, type.name(), json) > 0) {
            pusher.pushAfterCommit(userId, new LiveNotification(type.name(), payload));
        }
    }

    void withdrawFriendRequest(Long userId, Long requestId) {
        notificationRepository.deleteFriendRequest(userId, String.valueOf(requestId));
    }

    void markRateEventRead(Long userId, Long eventId) {
        notificationRepository.markRateEventRead(userId, String.valueOf(eventId));
    }

    /** Reminds everyone going to an event that ended in the last 24 hours, unless they already posted. */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void createRatingReminders(Instant now) {
        for (EventDetails event : eventsApi.findEndedBetween(now.minus(REMINDER_WINDOW), now)) {
            Set<Long> alreadyPosted = postsApi.userIdsWhoPosted(event.id());
            Map<String, Object> payload = Map.of(EVENT_ID, event.id(), EVENT_TITLE, event.title());
            List<Long> reminded = participationApi.listGoingUserIds(event.id()).stream()
                    .filter(userId -> !alreadyPosted.contains(userId))
                    .toList();
            reminded.forEach(userId -> inTransaction(() -> create(userId, NotificationType.RATE_EVENT, payload)));

            // A post written before its reminder was committed was not marked read by its listener, so check again.
            Set<Long> postedMeanwhile = postsApi.userIdsWhoPosted(event.id());
            reminded.stream()
                    .filter(postedMeanwhile::contains)
                    .forEach(userId -> inTransaction(() -> markRateEventRead(userId, event.id())));
        }
    }

    private void inTransaction(Runnable action) {
        transactions.executeWithoutResult(status -> action.run());
    }

    @Transactional(readOnly = true)
    List<NotificationDto> list(Long userId, boolean unreadOnly) {
        List<Notification> notifications = unreadOnly
                ? notificationRepository.findByUserIdAndReadAtIsNullOrderByCreatedAtDescIdDesc(userId, MAX_LISTED)
                : notificationRepository.findByUserIdOrderByCreatedAtDescIdDesc(userId, MAX_LISTED);
        return notifications.stream().map(NotificationDto::from).toList();
    }

    @Transactional(readOnly = true)
    long unreadCount(Long userId) {
        return notificationRepository.countByUserIdAndReadAtIsNull(userId);
    }

    void markRead(Long userId, Long notificationId) {
        notificationRepository.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> new NotFoundException("Notification " + notificationId + " not found"));
        notificationRepository.markRead(notificationId, userId);
    }

    void markAllRead(Long userId) {
        notificationRepository.markAllRead(userId);
    }
}
