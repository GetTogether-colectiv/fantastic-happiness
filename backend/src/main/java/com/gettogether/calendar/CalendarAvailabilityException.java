package com.gettogether.calendar;

/** Availability errors callers can handle without depending on Google or HTTP types. */
public final class CalendarAvailabilityException extends RuntimeException {

    public enum Reason {
        DISCONNECTED("Google Calendar is not connected"),
        RECONNECT_REQUIRED("Reconnect Google Calendar to check availability"),
        CONNECTION_CHANGED("Google Calendar connection changed. Try again."),
        GOOGLE_UNAVAILABLE("Google Calendar is unavailable"),
        UPSTREAM_FAILURE("Could not retrieve Google Calendar availability"),
        STORAGE_FAILURE("Could not load Google Calendar availability");

        private final String message;

        Reason(String message) {
            this.message = message;
        }
    }

    private final Reason reason;

    public CalendarAvailabilityException(Reason reason) {
        super(reason.message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
