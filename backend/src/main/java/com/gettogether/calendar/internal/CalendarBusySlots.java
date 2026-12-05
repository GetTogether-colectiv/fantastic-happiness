package com.gettogether.calendar.internal;

import com.gettogether.calendar.BusySlot;
import com.gettogether.calendar.CalendarAvailabilityException;
import com.gettogether.calendar.CalendarService;
import com.gettogether.calendar.internal.CalendarBusySlotCache.ConnectionKey;
import com.gettogether.shared.BadRequestException;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.gettogether.calendar.CalendarAvailabilityException.Reason.CONNECTION_CHANGED;
import static com.gettogether.calendar.CalendarAvailabilityException.Reason.DISCONNECTED;
import static com.gettogether.calendar.CalendarAvailabilityException.Reason.RECONNECT_REQUIRED;
import static com.gettogether.calendar.CalendarAvailabilityException.Reason.STORAGE_FAILURE;
import static com.gettogether.calendar.internal.CalendarOAuthDiagnostics.Reason.STORAGE_FAILED;
import static com.gettogether.calendar.internal.CalendarOAuthDiagnostics.Stage.PERSISTENCE;
import static com.gettogether.calendar.internal.CalendarOAuthDiagnostics.availability;
import static java.time.temporal.ChronoUnit.DAYS;

@Service
class CalendarBusySlots implements CalendarService {

    private final CalendarConnectionRepository connections;
    private final CalendarCredentials credentials;
    private final GoogleCalendarClient google;
    private final CalendarBusySlotCache cache;
    private final CalendarTime time;

    CalendarBusySlots(CalendarConnectionRepository connections, CalendarCredentials credentials,
                      GoogleCalendarClient google, CalendarBusySlotCache cache, CalendarTime time) {
        this.connections = connections;
        this.credentials = credentials;
        this.google = google;
        this.cache = cache;
        this.time = time;
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public List<BusySlot> busySlots(long userId, Instant from, Instant to) {
        if (!from.isBefore(to)) {
            throw new BadRequestException("from must be before to");
        }

        try {
            CalendarConnection connection = connections.findById(userId)
                    .orElseThrow(() -> new CalendarAvailabilityException(DISCONNECTED));
            if (time.needsRefresh(connection.getExpiresAt())) {
                return fetchAfterRefresh(connection, false, from, to);
            }
            try {
                return fetch(connection, from, to);
            } catch (GoogleCalendarClient.AccessTokenRejectedException exception) {
                return fetchAfterRefresh(connection, true, from, to);
            }
        } catch (DataAccessException | TransactionException exception) {
            availability(PERSISTENCE, STORAGE_FAILED);
            throw new CalendarAvailabilityException(STORAGE_FAILURE);
        }
    }

    private List<BusySlot> fetchAfterRefresh(CalendarConnection previous, boolean accessTokenRejected,
                                           Instant from, Instant to) {
        CalendarConnection refreshed = credentials.refresh(previous, accessTokenRejected)
                .orElseThrow(() -> new CalendarAvailabilityException(RECONNECT_REQUIRED));
        try {
            return fetch(refreshed, from, to);
        } catch (GoogleCalendarClient.AccessTokenRejectedException exception) {
            throw new CalendarAvailabilityException(RECONNECT_REQUIRED);
        }
    }

    private List<BusySlot> fetch(CalendarConnection connection, Instant from, Instant to) {
        ConnectionKey key = new ConnectionKey(connection.getUserId(), connection.getGeneration());
        Instant firstDay = from.truncatedTo(DAYS);
        Instant lastDay = to.minusNanos(1).truncatedTo(DAYS);
        if (DAYS.between(firstDay, lastDay) >= CalendarBusySlotCache.CAPACITY
                || lastDay.equals(Instant.MAX.truncatedTo(DAYS))) {
            List<BusySlot> slots = google.freeBusy(connection.getAccessToken(), from, to);
            requireCurrentConnection(key);
            return List.copyOf(slots);
        }

        List<Instant> days = new ArrayList<>();
        for (Instant day = firstDay; !day.isAfter(lastDay); day = day.plus(1, DAYS)) {
            days.add(day);
        }
        Map<Instant, List<BusySlot>> available = cache.read(key, days);
        Map<Instant, List<BusySlot>> fetched = loadMissingDays(connection.getAccessToken(), days, available);
        available.putAll(fetched);
        List<BusySlot> slots = assemble(days, available, from, to);
        requireCurrentConnection(key);
        if (!fetched.isEmpty()) {
            cache.write(key, fetched, time.now());
            // A disconnect or reconnect can commit between validation and cache publication.
            requireCurrentConnection(key);
        }
        return slots;
    }

    private Map<Instant, List<BusySlot>> loadMissingDays(String accessToken, List<Instant> days,
                                                       Map<Instant, List<BusySlot>> available) {
        Map<Instant, List<BusySlot>> fetched = new HashMap<>();
        for (int index = 0; index < days.size();) {
            Instant day = days.get(index);
            if (available.containsKey(day)) {
                index++;
                continue;
            }

            // Fetch consecutive misses in one FreeBusy request, including the empty days.
            int first = index;
            while (index < days.size() && !available.containsKey(days.get(index))) {
                fetched.put(days.get(index++), new ArrayList<>());
            }
            Instant end = days.get(index - 1).plus(1, DAYS);
            for (BusySlot slot : google.freeBusy(accessToken, days.get(first), end)) {
                for (Instant slotDay = slot.start().truncatedTo(DAYS);
                     slotDay.isBefore(slot.end()); slotDay = slotDay.plus(1, DAYS)) {
                    fetched.get(slotDay).add(clip(slot, slotDay, slotDay.plus(1, DAYS)));
                }
            }
        }
        return fetched;
    }

    private List<BusySlot> assemble(List<Instant> days, Map<Instant, List<BusySlot>> available,
                                   Instant from, Instant to) {
        List<BusySlot> slots = new ArrayList<>();
        for (Instant day : days) {
            for (BusySlot slot : available.get(day)) {
                if (!slot.end().isAfter(from) || !slot.start().isBefore(to)) {
                    continue;
                }
                BusySlot clipped = clip(slot, from, to);
                if (!slots.isEmpty() && slots.getLast().end().equals(day) && clipped.start().equals(day)) {
                    // Rejoin time across a cache-day boundary so the preview counts it once.
                    slots.set(slots.size() - 1, new BusySlot(slots.getLast().start(), clipped.end()));
                } else {
                    slots.add(clipped);
                }
            }
        }
        return List.copyOf(slots);
    }

    private static BusySlot clip(BusySlot slot, Instant from, Instant to) {
        return new BusySlot(slot.start().isBefore(from) ? from : slot.start(),
                slot.end().isAfter(to) ? to : slot.end());
    }

    private void requireCurrentConnection(ConnectionKey key) {
        UUID current = connections.findGeneration(key.userId()).orElse(null);
        if (!key.generation().equals(current)) {
            cache.evict(key);
            throw new CalendarAvailabilityException(current == null ? DISCONNECTED : CONNECTION_CHANGED);
        }
    }
}
