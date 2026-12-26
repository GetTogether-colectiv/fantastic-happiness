package com.gettogether.events.internal;

import com.gettogether.events.EventSummary;

import java.util.List;

/**
 * A page of events. {@code hiddenCount} counts this page's events hidden because the user is busy;
 * {@code calendarUnavailable} is true when the calendar could not be read and nothing was hidden.
 */
record EventPageResponse(List<EventSummary> content, int page, int totalPages, boolean last,
                         int hiddenCount, boolean calendarUnavailable) {
}
