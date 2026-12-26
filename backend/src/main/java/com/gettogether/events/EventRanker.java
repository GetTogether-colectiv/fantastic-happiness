package com.gettogether.events;

import java.util.List;

public interface EventRanker {

    List<RankedEvent> rank(Long userId, List<EventSummary> events);
}