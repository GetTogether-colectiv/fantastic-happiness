package com.gettogether.events;

import com.gettogether.shared.BadRequestException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EventQueryTests {

    @Test
    void defaultsToUpcomingEventsSoonestFirst() {
        EventQuery query = EventQuery.all();

        assertThat(query.when()).isEqualTo(EventTime.UPCOMING);
        assertThat(query.sort()).isEqualTo(EventSort.STARTS_AT);
        assertThat(query.direction()).isEqualTo(SortDirection.ASC);
        assertThat(query.categories()).isEmpty();
    }

    @Test
    void eachSortStartsInTheDirectionThatMakesSense() {
        assertThat(query(EventSort.FOR_YOU, null).direction()).isEqualTo(SortDirection.DESC);
        assertThat(query(EventSort.PUBLISHED, null).direction()).isEqualTo(SortDirection.DESC);
        assertThat(query(EventSort.PARTICIPANTS, null).direction()).isEqualTo(SortDirection.DESC);
        assertThat(query(EventSort.FILL_RATE, null).direction()).isEqualTo(SortDirection.DESC);
        assertThat(query(EventSort.DISTANCE, null).direction()).isEqualTo(SortDirection.ASC);
        assertThat(query(EventSort.PARTICIPANTS, SortDirection.ASC).direction()).isEqualTo(SortDirection.ASC);
    }

    @Test
    void blankTextAndCityMeanNoFilter() {
        EventQuery query = new EventQuery("  ", null, " ", null, null, null, null, null, null, null, null, null);

        assertThat(query.q()).isNull();
        assertThat(query.city()).isNull();
    }

    @Test
    void distanceNeedsTheUsersPlace() {
        assertThatThrownBy(() -> new EventQuery(null, null, null, null, null, null, null, null, null, 5.0, null, null)
                .requireValid()).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> query(EventSort.DISTANCE, null).requireValid())
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> new EventQuery(null, null, null, null, null, null, null, 46.0, null, null, null, null)
                .requireValid()).isInstanceOf(BadRequestException.class);
        assertThatCode(() -> new EventQuery(null, null, null, null, null, null, null, 46.0, 23.0, 5.0,
                EventSort.DISTANCE, null).requireValid()).doesNotThrowAnyException();
    }

    private EventQuery query(EventSort sort, SortDirection direction) {
        return new EventQuery(null, null, null, null, null, null, null, null, null, null, sort, direction);
    }
}
