package com.gettogether.calendar.internal;

import org.springframework.http.HttpStatus;

final class CalendarRequestException extends RuntimeException {

    private final HttpStatus status;

    private CalendarRequestException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    HttpStatus status() {
        return status;
    }

    static CalendarRequestException disconnected() {
        return new CalendarRequestException(HttpStatus.CONFLICT, "Google Calendar is not connected");
    }

    static CalendarRequestException reconnect() {
        return new CalendarRequestException(HttpStatus.CONFLICT, "Reconnect Google Calendar to check availability");
    }

    static CalendarRequestException unavailable() {
        return new CalendarRequestException(HttpStatus.SERVICE_UNAVAILABLE, "Google Calendar is unavailable");
    }

    static CalendarRequestException upstreamFailure() {
        return new CalendarRequestException(HttpStatus.BAD_GATEWAY, "Could not retrieve Google Calendar availability");
    }

    static CalendarRequestException storageFailure() {
        return new CalendarRequestException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not load Google Calendar availability");
    }
}
