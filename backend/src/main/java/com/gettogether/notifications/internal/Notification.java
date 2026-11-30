package com.gettogether.notifications.internal;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;

/**
 * Rows are created with {@link NotificationRepository#insertIfAbsent}, which keeps the unique indexes
 * from turning a repeated insert into an error, so this entity is only ever read.
 */
@Entity
@Table(name = "notifications")
class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long userId;
    @Enumerated(EnumType.STRING)
    private NotificationType type;
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> payload;
    private Instant createdAt;
    private Instant readAt;

    protected Notification() {
    }

    Long getId() {
        return id;
    }

    NotificationType getType() {
        return type;
    }

    Map<String, Object> getPayload() {
        return payload;
    }

    Instant getCreatedAt() {
        return createdAt;
    }

    Instant getReadAt() {
        return readAt;
    }
}
