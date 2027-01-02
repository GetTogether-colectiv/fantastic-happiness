package com.gettogether.events;

/** Only published events are visible to people other than their organizer and the admins. */
public enum EventStatus {
    PENDING,
    PUBLISHED,
    REJECTED
}
