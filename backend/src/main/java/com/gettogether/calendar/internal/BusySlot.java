package com.gettogether.calendar.internal;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.Instant;

record BusySlot(@JsonFormat(shape = JsonFormat.Shape.STRING) Instant start,
                @JsonFormat(shape = JsonFormat.Shape.STRING) Instant end) {
}
