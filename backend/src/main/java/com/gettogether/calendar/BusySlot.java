package com.gettogether.calendar;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.Instant;

/** A busy interval with an inclusive start and exclusive end. */
public record BusySlot(@JsonFormat(shape = JsonFormat.Shape.STRING) Instant start,
                       @JsonFormat(shape = JsonFormat.Shape.STRING) Instant end) {
}
