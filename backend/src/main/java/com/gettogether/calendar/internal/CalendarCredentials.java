package com.gettogether.calendar.internal;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

@Service
class CalendarCredentials {

    private static final long LOCK_NAMESPACE = 0x43414C454E444152L;

    private final JdbcTemplate jdbc;
    private final CalendarConnectionRepository connections;
    private final GoogleCalendarClient google;
    private final GoogleOAuthProperties properties;

    CalendarCredentials(JdbcTemplate jdbc, CalendarConnectionRepository connections,
                        GoogleCalendarClient google, GoogleOAuthProperties properties) {
        this.jdbc = jdbc;
        this.connections = connections;
        this.google = google;
        this.properties = properties;
    }

    @Transactional
    boolean connect(long userId, String code) {
        lockConnection(userId);
        return google.exchange(userId, code).map(connections::save).isPresent();
    }

    @Transactional
    void disconnect(long userId) {
        lockConnection(userId);
        connections.deleteById(userId);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    Optional<CalendarConnection> refresh(CalendarConnection previous, boolean accessTokenRejected) {
        long userId = previous.getUserId();
        lockConnection(userId);
        CalendarConnection current = connections.findById(userId).orElseThrow(CalendarRequestException::disconnected);

        if (current.getExpiresAt().isAfter(Instant.now())
                && (!accessTokenRejected || !current.hasSameCredentials(previous))) {
            return Optional.of(current);
        }
        if (!properties.isConfigured()) {
            throw CalendarRequestException.unavailable();
        }
        try {
            google.refresh(current);
            return Optional.of(current);
        } catch (GoogleCalendarClient.InvalidGrantException exception) {
            connections.delete(current);
            // Return normally so the removal commits before the caller returns a conflict.
            return Optional.empty();
        }
    }

    private void lockConnection(long userId) {
        // A per-user transaction lock also covers the interval when no connection row exists.
        jdbc.query("SELECT pg_advisory_xact_lock(?)", rows -> { }, LOCK_NAMESPACE ^ userId);
    }
}
