package com.gettogether.calendar.internal;

import com.gettogether.shared.BadRequestException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

@Service
class CalendarBusySlots {

    private final CalendarConnectionRepository connections;
    private final CalendarCredentials credentials;
    private final GoogleCalendarClient google;

    CalendarBusySlots(CalendarConnectionRepository connections, CalendarCredentials credentials,
                      GoogleCalendarClient google) {
        this.connections = connections;
        this.credentials = credentials;
        this.google = google;
    }

    List<BusySlot> find(long userId, Instant from, Instant to) {
        if (!from.isBefore(to)) {
            throw new BadRequestException("from must be before to");
        }
        CalendarConnection connection = connections.findById(userId)
                .orElseThrow(CalendarRequestException::disconnected);

        if (!connection.getExpiresAt().isAfter(Instant.now())) {
            return fetchAfterRefresh(connection, false, from, to);
        }
        try {
            return google.freeBusy(connection.getAccessToken(), from, to);
        } catch (GoogleCalendarClient.AccessTokenRejectedException exception) {
            return fetchAfterRefresh(connection, true, from, to);
        }
    }

    private List<BusySlot> fetchAfterRefresh(CalendarConnection previous, boolean accessTokenRejected,
                                           Instant from, Instant to) {
        CalendarConnection refreshed = credentials.refresh(previous, accessTokenRejected)
                .orElseThrow(CalendarRequestException::reconnect);
        try {
            return google.freeBusy(refreshed.getAccessToken(), from, to);
        } catch (GoogleCalendarClient.AccessTokenRejectedException exception) {
            throw CalendarRequestException.reconnect();
        }
    }
}
