package com.gettogether.recap.internal;

import com.gettogether.events.EventSummary;

import java.util.List;
import java.util.Optional;

@FunctionalInterface
interface TitleBadgeRule {

    Optional<StatsTitle> match(List<EventSummary> attendedEvents, RecapStats stats);
}
