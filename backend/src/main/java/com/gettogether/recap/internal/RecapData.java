package com.gettogether.recap.internal;

import com.gettogether.events.EventSummary;
import com.gettogether.participation.ParticipationStatus;

import java.util.List;
import java.util.Map;
record RecapData(
        List<EventSummary> attendedEvents,
        Map<Long, Integer> ratings,
        Map<ParticipationStatus, Long> swipeCounts) {
}
