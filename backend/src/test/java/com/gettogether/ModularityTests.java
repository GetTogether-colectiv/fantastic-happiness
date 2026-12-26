package com.gettogether;

import com.gettogether.calendar.AvailabilityFilter;
import com.gettogether.calendar.BusySlot;
import com.gettogether.calendar.CalendarApi;
import com.gettogether.calendar.TimeRange;
import com.gettogether.calendar.CalendarAvailabilityException;
import com.gettogether.calendar.CalendarService;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.docs.Documenter;

import static org.assertj.core.api.Assertions.assertThat;

class ModularityTests {

    private final ApplicationModules modules = ApplicationModules.of(GetTogetherApplication.class);

    @Test
    void verifiesModuleStructure() {
        modules.verify();
        modules.forEach(System.out::println);
    }

    @Test
    void writesModuleDocumentation() {
        new Documenter(modules).writeDocumentation();
    }

    @Test
    void exposesTheCalendarAvailabilityContract() {
        var calendar = modules.getModuleByName("calendar").orElseThrow();
        assertThat(calendar.isExposed(CalendarService.class)).isTrue();
        assertThat(calendar.isExposed(BusySlot.class)).isTrue();
        assertThat(calendar.isExposed(CalendarAvailabilityException.class)).isTrue();
        assertThat(calendar.isExposed(CalendarApi.class)).isTrue();
        assertThat(calendar.isExposed(AvailabilityFilter.class)).isTrue();
        assertThat(calendar.isExposed(TimeRange.class)).isTrue();
    }
}
