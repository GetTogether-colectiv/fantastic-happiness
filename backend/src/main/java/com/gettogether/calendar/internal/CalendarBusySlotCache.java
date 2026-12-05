package com.gettogether.calendar.internal;

import com.gettogether.calendar.BusySlot;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
class CalendarBusySlotCache {

    private static final Duration TTL = Duration.ofMinutes(10);
    static final int CAPACITY = 4096;

    private final CalendarTime time;
    private final Map<Key, Entry> entries = new LinkedHashMap<>(16, 0.75f, true);

    CalendarBusySlotCache(CalendarTime time) {
        this.time = time;
    }

    synchronized Map<Instant, List<BusySlot>> read(ConnectionKey connection, List<Instant> days) {
        Instant now = time.now();
        Map<Instant, List<BusySlot>> found = new HashMap<>();
        for (Instant day : days) {
            Key key = new Key(connection, day);
            Entry entry = entries.get(key);
            if (entry != null && entry.expiresAt().isAfter(now)) {
                found.put(day, entry.slots());
            } else if (entry != null) {
                entries.remove(key);
            }
        }
        return found;
    }

    synchronized void write(ConnectionKey connection, Map<Instant, List<BusySlot>> days, Instant fetchedAt) {
        entries.values().removeIf(entry -> !entry.expiresAt().isAfter(fetchedAt));
        Instant expiresAt = fetchedAt.plus(TTL);
        days.forEach((day, slots) -> {
            Key key = new Key(connection, day);
            Entry previous = entries.get(key);
            if (previous == null || !previous.expiresAt().isAfter(expiresAt)) {
                entries.put(key, new Entry(List.copyOf(slots), expiresAt));
            }
        });
        while (entries.size() > CAPACITY) {
            entries.remove(entries.keySet().iterator().next());
        }
    }

    synchronized void evict(ConnectionKey connection) {
        entries.keySet().removeIf(key -> key.connection().equals(connection));
    }

    record ConnectionKey(long userId, UUID generation) {
    }

    private record Key(ConnectionKey connection, Instant day) {
    }

    private record Entry(List<BusySlot> slots, Instant expiresAt) {
    }
}
