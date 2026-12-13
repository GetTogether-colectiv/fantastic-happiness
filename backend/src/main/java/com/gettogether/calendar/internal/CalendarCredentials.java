package com.gettogether.calendar.internal;

import com.gettogether.calendar.CalendarAvailabilityException;
import com.gettogether.calendar.internal.CalendarBusySlotCache.ConnectionKey;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Optional;
import java.util.UUID;

import static com.gettogether.calendar.CalendarAvailabilityException.Reason.DISCONNECTED;
import static com.gettogether.calendar.CalendarAvailabilityException.Reason.GOOGLE_UNAVAILABLE;

@Service
class CalendarCredentials {

    private static final long LOCK_NAMESPACE = 0x43414C454E444152L;

    private final JdbcTemplate jdbc;
    private final CalendarConnectionRepository connections;
    private final GoogleCalendarClient google;
    private final GoogleOAuthProperties properties;
    private final CalendarTime time;
    private final CalendarBusySlotCache cache;

    CalendarCredentials(JdbcTemplate jdbc, CalendarConnectionRepository connections,
                        GoogleCalendarClient google, GoogleOAuthProperties properties,
                        CalendarTime time, CalendarBusySlotCache cache) {
        this.jdbc = jdbc;
        this.connections = connections;
        this.google = google;
        this.properties = properties;
        this.time = time;
        this.cache = cache;
    }

    @Transactional
    boolean connect(long userId, String code) {
        lockConnection(userId);
        Optional<UUID> previous = connections.findGeneration(userId);
        Optional<CalendarConnection> connection = google.exchange(userId, code);
        if (connection.isEmpty()) {
            return false;
        }
        connections.save(connection.get());
        previous.ifPresent(generation -> evictAfterCommit(userId, generation));
        return true;
    }

    @Transactional
    void disconnect(long userId) {
        lockConnection(userId);
        connections.findById(userId).ifPresent(connection -> {
            google.revoke(connection.getRefreshToken());
            connections.delete(connection);
            evictAfterCommit(userId, connection.getGeneration());
        });
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    Optional<CalendarConnection> refresh(CalendarConnection previous, boolean accessTokenRejected) {
        long userId = previous.getUserId();
        lockConnection(userId);
        CalendarConnection current = connections.findById(userId)
                .orElseThrow(() -> new CalendarAvailabilityException(DISCONNECTED));

        if (!time.needsRefresh(current.getExpiresAt())
                && (!accessTokenRejected || !current.hasSameCredentials(previous))) {
            return Optional.of(current);
        }
        if (!properties.isConfigured()) {
            throw new CalendarAvailabilityException(GOOGLE_UNAVAILABLE);
        }
        try {
            google.refresh(current);
            return Optional.of(current);
        } catch (GoogleCalendarClient.InvalidGrantException exception) {
            connections.delete(current);
            evictAfterCommit(userId, current.getGeneration());
            // Return normally so the removal commits before the caller returns a conflict.
            return Optional.empty();
        }
    }

    private void lockConnection(long userId) {
        // A per-user transaction lock also covers the interval when no connection row exists.
        jdbc.query("SELECT pg_advisory_xact_lock(?)", rows -> { }, LOCK_NAMESPACE ^ userId);
    }

    private void evictAfterCommit(long userId, UUID generation) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                cache.evict(new ConnectionKey(userId, generation));
            }
        });
    }
}
