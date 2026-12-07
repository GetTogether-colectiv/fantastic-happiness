package com.gettogether.events.internal;

import com.gettogether.shared.BadRequestException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EventSortTests {

    @Test
    void parsesBothSortsIgnoringCaseAndSurroundingSpaces() {
        assertThat(EventSort.fromParameter("forYou")).isEqualTo(EventSort.FOR_YOU);
        assertThat(EventSort.fromParameter("FORYOU")).isEqualTo(EventSort.FOR_YOU);
        assertThat(EventSort.fromParameter("soonest")).isEqualTo(EventSort.SOONEST);
        assertThat(EventSort.fromParameter("  Soonest ")).isEqualTo(EventSort.SOONEST);
    }

    @Test
    void rejectsAnythingElse() {
        assertThatThrownBy(() -> EventSort.fromParameter("best"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("sort must be forYou or soonest");
        assertThatThrownBy(() -> EventSort.fromParameter("for_you")).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> EventSort.fromParameter(" ")).isInstanceOf(BadRequestException.class);
    }
}