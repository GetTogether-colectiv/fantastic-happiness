package com.gettogether.recap.internal;

import com.gettogether.events.EventSummary;
import com.gettogether.participation.ParticipationStatus;
import com.gettogether.shared.EventCategory;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

class TitleTestEvents {

    static final LocalTime MORNING = LocalTime.of(10, 0);
    static final LocalTime AFTERNOON = LocalTime.of(15, 0);
    static final LocalTime NIGHT = LocalTime.of(20, 0);

    private static final LocalDate FIRST_DAY = LocalDate.of(2026, 11, 1);

    final List<EventSummary> events = new ArrayList<>();

    TitleTestEvents add(int count, EventCategory category, LocalTime localStart) {
        for (int i = 0; i < count; i++) {
            Instant start = FIRST_DAY.plusDays(events.size()).atTime(localStart)
                    .atZone(StatsCalculator.EVENTS_TIME_ZONE).toInstant();
            long id = events.size() + 1L;
            events.add(new EventSummary(id, "Event " + id, category, start, start.plus(Duration.ofHours(2)),
                    "Cluj-Napoca", "Form Space", null, null, null, null, 0, null));
        }
        return this;
    }

    RecapStats stats(int eventsWithFriends) {
        return StatsCalculator.calculate(events, Map.of(), Map.<ParticipationStatus, Long>of(),
                new FriendsAtEvents(null, eventsWithFriends));
    }
}
