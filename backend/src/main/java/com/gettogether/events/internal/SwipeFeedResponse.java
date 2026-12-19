package com.gettogether.events.internal;

import com.gettogether.events.EventSummary;

import java.util.List;

/**
 * The next swipe cards. {@code hiddenCount} counts events skipped because the user is busy;
 * {@code calendarUnavailable} is true when the calendar could not be read and nothing was hidden;
 * {@code joinedIds} are the events in {@code content} the user is already going to.
 */
record SwipeFeedResponse(List<EventSummary> content, int hiddenCount, boolean calendarUnavailable, List<Long> joinedIds) {
}
