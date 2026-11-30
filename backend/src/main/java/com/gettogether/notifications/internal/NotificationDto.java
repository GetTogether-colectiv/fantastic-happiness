package com.gettogether.notifications.internal;

import java.time.Instant;
import java.util.Map;

record NotificationDto(Long id, NotificationType type, Map<String, Object> payload, Instant createdAt,
        Instant readAt) {

    static NotificationDto from(Notification notification) {
        return new NotificationDto(notification.getId(), notification.getType(), notification.getPayload(),
                notification.getCreatedAt(), notification.getReadAt());
    }
}
