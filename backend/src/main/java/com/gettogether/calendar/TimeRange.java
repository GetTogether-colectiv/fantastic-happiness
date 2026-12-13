package com.gettogether.calendar;

import java.time.Instant;

/** A time range with an inclusive start and exclusive end, such as an event's duration. */
public record TimeRange(Instant start, Instant end) {
}
