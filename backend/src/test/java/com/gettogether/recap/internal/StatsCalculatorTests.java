package com.gettogether.recap.internal;

import com.gettogether.events.EventSummary;
import com.gettogether.participation.ParticipationStatus;
import com.gettogether.recap.internal.RecapStats.CategoryStat;
import com.gettogether.recap.internal.RecapStats.LocationStat;
import com.gettogether.shared.EventCategory;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class StatsCalculatorTests {

    // December, so Bucharest is UTC+2. 2026-12-04 is a Friday.
    private static final Instant FRIDAY_EVENING = Instant.parse("2026-12-04T17:00:00Z");
    private static final String FORM_SPACE = "Form Space";
    private static final String FLIGHT_PARK = "Flight Park";
    private static final Map<Long, Integer> NO_RATINGS = Map.of();
    private static final Map<ParticipationStatus, Long> NO_SWIPES =
            Map.of(ParticipationStatus.GOING, 0L, ParticipationStatus.NOT_INTERESTED, 0L);

    @Test
    void countsEventsHoursAndEventsPerCategoryFromMostToLeast() {
        List<EventSummary> events = List.of(
                event(1, EventCategory.MUSIC, FRIDAY_EVENING.minus(Duration.ofDays(7)), Duration.ofHours(2), FORM_SPACE),
                event(2, EventCategory.SPORTS, FRIDAY_EVENING.minus(Duration.ofDays(3)), Duration.ofMinutes(90), FLIGHT_PARK),
                event(3, EventCategory.MUSIC, FRIDAY_EVENING, Duration.ofMinutes(210), FORM_SPACE));

        RecapStats stats = StatsCalculator.calculate(events, NO_RATINGS, NO_SWIPES, FriendsAtEvents.NONE);

        assertThat(stats.eventsAttended()).isEqualTo(3);
        assertThat(stats.hoursSpent()).isEqualTo(7); // 2 h + 1.5 h + 3.5 h
        assertThat(stats.categoryCounts()).containsExactly(
                Map.entry(EventCategory.MUSIC, 2L),
                Map.entry(EventCategory.SPORTS, 1L));
        assertThat(stats.favoriteCategory()).isEqualTo(new CategoryStat(EventCategory.MUSIC, 2));
        assertThat(stats.topLocation()).isEqualTo(new LocationStat(FORM_SPACE, 2));
    }

    @Test
    void roundsHoursToTheNearestHour() {
        List<EventSummary> events = List.of(
                event(1, EventCategory.ART, FRIDAY_EVENING, Duration.ofMinutes(100), FORM_SPACE));

        assertThat(StatsCalculator.calculate(events, NO_RATINGS, NO_SWIPES, FriendsAtEvents.NONE).hoursSpent()).isEqualTo(2);
    }

    @Test
    void breaksTiesByTheMostRecentEvent() {
        List<EventSummary> events = List.of(
                event(1, EventCategory.MUSIC, FRIDAY_EVENING.minus(Duration.ofDays(30)), Duration.ofHours(2), FORM_SPACE),
                event(2, EventCategory.SPORTS, FRIDAY_EVENING, Duration.ofHours(2), FLIGHT_PARK));

        RecapStats stats = StatsCalculator.calculate(events, NO_RATINGS, NO_SWIPES, FriendsAtEvents.NONE);

        assertThat(stats.favoriteCategory()).isEqualTo(new CategoryStat(EventCategory.SPORTS, 1));
        assertThat(stats.topLocation()).isEqualTo(new LocationStat(FLIGHT_PARK, 1));
        assertThat(stats.categoryCounts().keySet()).containsExactly(EventCategory.SPORTS, EventCategory.MUSIC);
    }

    @Test
    void countsTheWeekdayInBucharestTime() {
        // 22:30 UTC on Friday is already 00:30 on Saturday in Bucharest.
        Instant lateFridayUtc = Instant.parse("2026-12-04T22:30:00Z");
        List<EventSummary> events = List.of(
                event(1, EventCategory.NIGHTLIFE, lateFridayUtc, Duration.ofHours(3), FORM_SPACE),
                event(2, EventCategory.NIGHTLIFE, lateFridayUtc.minus(Duration.ofDays(7)), Duration.ofHours(3), FORM_SPACE),
                event(3, EventCategory.MUSIC, FRIDAY_EVENING, Duration.ofHours(2), FORM_SPACE));

        assertThat(StatsCalculator.calculate(events, NO_RATINGS, NO_SWIPES, FriendsAtEvents.NONE).favoriteWeekday())
                .isEqualTo(DayOfWeek.SATURDAY);
    }

    @Test
    void averagesRatingsRoundedToOneDecimal() {
        Map<Long, Integer> ratings = Map.of(1L, 4, 2L, 5, 3L, 4);

        assertThat(StatsCalculator.calculate(List.of(), ratings, NO_SWIPES, FriendsAtEvents.NONE).averageRating())
                .isEqualTo(new BigDecimal("4.3"));
    }

    @Test
    void calculatesTheRightSwipePercentage() {
        Map<ParticipationStatus, Long> swipes =
                Map.of(ParticipationStatus.GOING, 7L, ParticipationStatus.NOT_INTERESTED, 13L);

        assertThat(StatsCalculator.calculate(List.of(), NO_RATINGS, swipes, FriendsAtEvents.NONE).rightSwipePercent())
                .isEqualTo(35);
    }

    @Test
    void passesTheFriendStatsThrough() {
        EventBuddy buddy = new EventBuddy(2L, "Ana Pop", null, 5);

        RecapStats stats = StatsCalculator.calculate(List.of(), NO_RATINGS, NO_SWIPES, new FriendsAtEvents(buddy, 7));

        assertThat(stats.buddy()).isSameAs(buddy);
        assertThat(stats.eventsWithFriends()).isEqualTo(7);
    }

    @Test
    void leavesFieldsWithoutDataEmpty() {
        RecapStats stats = StatsCalculator.calculate(List.of(), NO_RATINGS, NO_SWIPES, FriendsAtEvents.NONE);

        assertThat(stats.eventsAttended()).isZero();
        assertThat(stats.hoursSpent()).isZero();
        assertThat(stats.categoryCounts()).isEmpty();
        assertThat(stats.favoriteCategory()).isNull();
        assertThat(stats.favoriteWeekday()).isNull();
        assertThat(stats.topLocation()).isNull();
        assertThat(stats.averageRating()).isNull();
        assertThat(stats.buddy()).isNull();
        assertThat(stats.eventsWithFriends()).isZero();
        assertThat(stats.rightSwipePercent()).isNull();
    }

    private static EventSummary event(long id, EventCategory category, Instant startsAt, Duration length,
            String location) {
        return new EventSummary(id, "Event " + id, category, startsAt, startsAt.plus(length), "Cluj-Napoca",
                location, null, null, null, null, 0, null);
    }
}
