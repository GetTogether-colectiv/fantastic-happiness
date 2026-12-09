package com.gettogether.calendar.internal;

import com.gettogether.calendar.AvailabilityFilter;
import com.gettogether.calendar.CalendarApi;
import com.gettogether.calendar.CalendarAvailabilityException;
import com.gettogether.calendar.CalendarService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

import java.time.Instant;

import static com.gettogether.calendar.CalendarAvailabilityException.Reason.DISCONNECTED;

@Service
class CalendarAvailability implements CalendarApi {

    private static final Logger LOG = LoggerFactory.getLogger(CalendarAvailability.class);

    private final CalendarConnectionRepository connections;
    private final CalendarService calendar;

    CalendarAvailability(CalendarConnectionRepository connections, CalendarService calendar) {
        this.connections = connections;
        this.calendar = calendar;
    }

    @Override
    public boolean isConnected(Long userId) {
        try {
            return userId != null && connections.existsById(userId);
        } catch (DataAccessException exception) {
            LOG.warn("Could not check calendar connection: {}", exception.getMessage());
            return false;
        }
    }

    @Override
    public AvailabilityFilter availabilityFilter(Long userId, Instant from, Instant to) {
        if (userId == null || from == null || to == null || !from.isBefore(to)) {
            return AvailabilityFilter.acceptAll();
        }
        try {
            return new AvailabilityFilter(calendar.busySlots(userId, from, to), false);
        } catch (CalendarAvailabilityException exception) {
            if (exception.reason() == DISCONNECTED) {
                return AvailabilityFilter.acceptAll();
            }
            LOG.warn("Calendar availability unavailable, showing events unfiltered: {}", exception.reason());
            return AvailabilityFilter.calendarUnavailable();
        } catch (RuntimeException exception) {
            LOG.error("Unexpected calendar availability failure, showing events unfiltered", exception);
            return AvailabilityFilter.calendarUnavailable();
        }
    }
}
