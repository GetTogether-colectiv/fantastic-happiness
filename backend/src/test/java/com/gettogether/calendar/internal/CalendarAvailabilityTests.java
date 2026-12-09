package com.gettogether.calendar.internal;

import com.gettogether.calendar.AvailabilityFilter;
import com.gettogether.calendar.BusySlot;
import com.gettogether.calendar.CalendarAvailabilityException;
import com.gettogether.calendar.CalendarService;
import com.gettogether.calendar.TimeRange;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class CalendarAvailabilityTests {

    private static final long USER = 1L;
    private static final Instant FROM = Instant.parse("2030-01-01T00:00:00Z");
    private static final Instant TO = Instant.parse("2030-01-02T00:00:00Z");

    private final CalendarConnectionRepository connections = mock(CalendarConnectionRepository.class);
    private final CalendarService calendar = mock(CalendarService.class);
    private final CalendarAvailability availability = new CalendarAvailability(connections, calendar);

    @Test
    void reportsWhetherTheUserHasAConnection() {
        when(connections.existsById(USER)).thenReturn(true);

        assertThat(availability.isConnected(USER)).isTrue();
        assertThat(availability.isConnected(2L)).isFalse();
        assertThat(availability.isConnected(null)).isFalse();
    }

    @Test
    void loadsBusySlotsOnceAndRejectsOnlyOverlappingRanges() {
        when(calendar.busySlots(USER, FROM, TO)).thenReturn(List.of(slot("10:00", "12:00")));

        AvailabilityFilter filter = availability.availabilityFilter(USER, FROM, TO);

        assertThat(filter.unavailable()).isFalse();
        assertThat(filter.test(range("09:00", "10:00"))).as("ends when busy starts").isTrue();
        assertThat(filter.test(range("12:00", "13:00"))).as("starts when busy ends").isTrue();
        assertThat(filter.test(range("09:00", "10:30"))).as("overlaps the start").isFalse();
        assertThat(filter.test(range("11:00", "11:30"))).as("inside").isFalse();
        assertThat(filter.test(range("08:00", "14:00"))).as("covers").isFalse();
        assertThat(filter.test(new TimeRange(null, null))).as("no times").isTrue();
        verify(calendar, times(1)).busySlots(anyLong(), any(), any());
    }

    @ParameterizedTest
    @EnumSource(value = CalendarAvailabilityException.Reason.class, names = "DISCONNECTED", mode = EnumSource.Mode.EXCLUDE)
    void acceptsEverythingAndFlagsTheFilterWhenTheCalendarFails(CalendarAvailabilityException.Reason reason) {
        when(calendar.busySlots(USER, FROM, TO)).thenThrow(new CalendarAvailabilityException(reason));

        AvailabilityFilter filter = availability.availabilityFilter(USER, FROM, TO);

        assertThat(filter.unavailable()).isTrue();
        assertThat(filter.test(range("10:00", "12:00"))).isTrue();
    }

    @Test
    void acceptsEverythingAndFlagsTheFilterOnUnexpectedErrors() {
        when(calendar.busySlots(USER, FROM, TO)).thenThrow(new IllegalStateException("boom"));

        AvailabilityFilter filter = availability.availabilityFilter(USER, FROM, TO);

        assertThat(filter.unavailable()).isTrue();
        assertThat(filter.test(range("10:00", "12:00"))).isTrue();
    }

    @Test
    void acceptsEverythingWithoutAWarningWhenDisconnected() {
        when(calendar.busySlots(USER, FROM, TO))
                .thenThrow(new CalendarAvailabilityException(CalendarAvailabilityException.Reason.DISCONNECTED));

        AvailabilityFilter filter = availability.availabilityFilter(USER, FROM, TO);

        assertThat(filter.unavailable()).isFalse();
        assertThat(filter.test(range("10:00", "12:00"))).isTrue();
    }

    @Test
    void skipsGoogleForAnEmptyWindow() {
        assertThat(availability.availabilityFilter(USER, TO, FROM).test(range("10:00", "12:00"))).isTrue();
        assertThat(availability.availabilityFilter(USER, FROM, FROM).unavailable()).isFalse();
        verifyNoInteractions(calendar);
    }

    private static BusySlot slot(String start, String end) {
        return new BusySlot(at(start), at(end));
    }

    private static TimeRange range(String start, String end) {
        return new TimeRange(at(start), at(end));
    }

    private static Instant at(String time) {
        return Instant.parse("2030-01-01T" + time + ":00Z");
    }
}
