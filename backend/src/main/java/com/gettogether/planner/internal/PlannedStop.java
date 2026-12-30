package com.gettogether.planner.internal;

import com.gettogether.events.EventSummary;

/**
 * One event of the itinerary. The distance and walk are null for the first stop and when either event has
 * no coordinates.
 */
record PlannedStop(EventSummary event, boolean alreadyGoing, Integer walkMinutesFromPrevious,
                   Double distanceFromPreviousKm) {
}
