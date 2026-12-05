package com.gettogether.calendar.internal;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

@Component
class CalendarTime {

    private static final Duration REFRESH_THRESHOLD = Duration.ofMinutes(1);

    Instant now() {
        return Instant.now();
    }

    boolean needsRefresh(Instant expiry) {
        return expiry.isBefore(now().plus(REFRESH_THRESHOLD));
    }
}
