package com.gettogether.notifications.internal;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

interface NotificationRepository extends JpaRepository<Notification, Long> {

    List<Notification> findByUserIdOrderByCreatedAtDescIdDesc(Long userId, Limit limit);

    List<Notification> findByUserIdAndReadAtIsNullOrderByCreatedAtDescIdDesc(Long userId, Limit limit);

    Optional<Notification> findByIdAndUserId(Long id, Long userId);

    long countByUserIdAndReadAtIsNull(Long userId);

    @Modifying
    @Query(value = """
            INSERT INTO notifications (user_id, type, payload)
            VALUES (:userId, :type, CAST(:payload AS jsonb))
            ON CONFLICT DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(@Param("userId") Long userId, @Param("type") String type, @Param("payload") String payload);

    @Modifying(clearAutomatically = true)
    @Query("update Notification n set n.readAt = current_timestamp where n.id = :id and n.userId = :userId and n.readAt is null")
    int markRead(@Param("id") Long id, @Param("userId") Long userId);

    @Modifying(clearAutomatically = true)
    @Query("update Notification n set n.readAt = current_timestamp where n.userId = :userId and n.readAt is null")
    int markAllRead(@Param("userId") Long userId);

    @Modifying(clearAutomatically = true)
    @Query(value = """
            UPDATE notifications SET read_at = now()
            WHERE user_id = :userId AND type = 'RATE_EVENT' AND payload ->> 'eventId' = :eventId AND read_at IS NULL
            """, nativeQuery = true)
    int markRateEventRead(@Param("userId") Long userId, @Param("eventId") String eventId);

    @Modifying(clearAutomatically = true)
    @Query(value = """
            DELETE FROM notifications
            WHERE user_id = :userId AND type = 'FRIEND_REQUEST' AND payload ->> 'requestId' = :requestId
            """, nativeQuery = true)
    int deleteFriendRequest(@Param("userId") Long userId, @Param("requestId") String requestId);
}
