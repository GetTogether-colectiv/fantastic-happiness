package com.gettogether.events.internal;

import com.gettogether.TestcontainersConfiguration;
import com.gettogether.events.EventSort;
import com.gettogether.events.EventTime;
import com.gettogether.events.SortDirection;
import com.gettogether.shared.EventCategory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs every filter and sort against a real database, on events created here and found by a unique title tag.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class EventSpecificationsTests {

    private static final double CLUJ_LATITUDE = 46.7712;
    private static final double CLUJ_LONGITUDE = 23.6236;
    private static final double TURDA_LATITUDE = 46.5667;
    private static final double TURDA_LONGITUDE = 23.7833;
    private static final double BUCHAREST_LATITUDE = 44.4268;
    private static final double BUCHAREST_LONGITUDE = 26.1025;

    @Autowired
    private EventRepository repository;

    @Autowired
    private JdbcTemplate jdbc;

    private final String tag = "spec-" + UUID.randomUUID();
    private final Instant now = Instant.now();

    @BeforeEach
    void createEvents() {
        //                title     category            starts  hours city          lat              lon              cap going created
        insert("upcoming", EventCategory.MUSIC, 24, 2, "Cluj-Napoca", CLUJ_LATITUDE, CLUJ_LONGITUDE, 10, 5, -3);
        insert("later", EventCategory.TECH, 48, 2, "Turda", TURDA_LATITUDE, TURDA_LONGITUDE, 4, 4, -1);
        insert("now", EventCategory.FOOD, -1, 3, "Bucharest", BUCHAREST_LATITUDE, BUCHAREST_LONGITUDE, null, 9, -2);
        insert("past", EventCategory.MUSIC, -48, 2, "Cluj-Napoca", null, null, 20, 0, -4);
    }

    @AfterEach
    void removeEvents() {
        jdbc.update("DELETE FROM events WHERE title LIKE ?", tag + "%");
    }

    @Test
    void timeSeparatesUpcomingHappeningNowAndPast() {
        assertThat(titles(EventSpecifications.happening(EventTime.UPCOMING, now))).containsExactlyInAnyOrder("upcoming", "later");
        assertThat(titles(EventSpecifications.happening(EventTime.HAPPENING_NOW, now))).containsExactly("now");
        assertThat(titles(EventSpecifications.happening(EventTime.PAST, now))).containsExactly("past");
        assertThat(titles(EventSpecifications.happening(EventTime.ALL, now)))
                .containsExactlyInAnyOrder("upcoming", "later", "now", "past");
    }

    @Test
    void categoriesAcceptSeveralValuesAndNone() {
        assertThat(titles(EventSpecifications.inCategories(List.of(EventCategory.MUSIC, EventCategory.TECH))))
                .containsExactlyInAnyOrder("upcoming", "later", "past");
        assertThat(titles(EventSpecifications.inCategories(List.of(EventCategory.FOOD)))).containsExactly("now");
        assertThat(titles(EventSpecifications.inCategories(List.of()))).hasSize(4);
    }

    @Test
    void cityIgnoresCase() {
        assertThat(titles(EventSpecifications.inCity("cluj-napoca"))).containsExactlyInAnyOrder("upcoming", "past");
    }

    @Test
    void searchLooksInTheTitleIgnoringCaseAndTreatsWildcardsAsText() {
        assertThat(titles(EventSpecifications.matchingText("UPCO", List.of()))).containsExactly("upcoming");
        assertThat(titles(EventSpecifications.matchingText("%", List.of()))).isEmpty();
        assertThat(titles(EventSpecifications.matchingText("_", List.of()))).isEmpty();
    }

    @Test
    void searchAlsoFindsEventsOfTheGivenOrganizers() {
        assertThat(titles(EventSpecifications.matchingText("nothing like this", List.of(1L)))).hasSize(4);
        assertThat(titles(EventSpecifications.matchingText("nothing like this", List.of(999_999L)))).isEmpty();
    }

    @Test
    void datesFilterOnTheStartTime() {
        assertThat(titles(EventSpecifications.startsBetween(now.plus(12, ChronoUnit.HOURS), now.plus(30, ChronoUnit.HOURS))))
                .containsExactly("upcoming");
        assertThat(titles(EventSpecifications.startsBetween(now.plus(30, ChronoUnit.HOURS), null)))
                .containsExactly("later");
        assertThat(titles(EventSpecifications.startsBetween(null, now.minus(30, ChronoUnit.HOURS))))
                .containsExactly("past");
    }

    @Test
    void freeSpotsKeepsEventsWithoutCapacityAndDropsFullOnes() {
        assertThat(titles(EventSpecifications.hasFreeSpots(true))).containsExactlyInAnyOrder("upcoming", "now", "past");
        assertThat(titles(EventSpecifications.hasFreeSpots(false))).hasSize(4);
        assertThat(titles(EventSpecifications.hasFreeSpots(null))).hasSize(4);
    }

    @Test
    void radiusKeepsNearbyEventsAndDropsFarOnesAndOnesWithoutCoordinates() {
        assertThat(titles(EventSpecifications.withinRadius(CLUJ_LATITUDE, CLUJ_LONGITUDE, 5.0))).containsExactly("upcoming");
        assertThat(titles(EventSpecifications.withinRadius(CLUJ_LATITUDE, CLUJ_LONGITUDE, 50.0)))
                .containsExactlyInAnyOrder("upcoming", "later");
        assertThat(titles(EventSpecifications.withinRadius(CLUJ_LATITUDE, CLUJ_LONGITUDE, 500.0)))
                .containsExactlyInAnyOrder("upcoming", "later", "now");
    }

    @Test
    void radiusWithoutAPlaceDoesNotFilter() {
        assertThat(titles(EventSpecifications.withinRadius(null, null, 5.0))).hasSize(4);
    }

    @Test
    void sortsByStartTimeBothWays() {
        assertThat(ordered(EventSort.STARTS_AT, SortDirection.ASC)).containsExactly("past", "now", "upcoming", "later");
        assertThat(ordered(EventSort.STARTS_AT, SortDirection.DESC)).containsExactly("later", "upcoming", "now", "past");
    }

    @Test
    void forYouCandidatesComeInStartTimeOrderWhateverTheDirection() {
        assertThat(ordered(EventSort.FOR_YOU, SortDirection.ASC)).containsExactly("past", "now", "upcoming", "later");
        assertThat(ordered(EventSort.FOR_YOU, SortDirection.DESC)).containsExactly("past", "now", "upcoming", "later");
    }

    @Test
    void sortsByPublicationDateBothWays() {
        assertThat(ordered(EventSort.PUBLISHED, SortDirection.DESC)).containsExactly("later", "now", "upcoming", "past");
        assertThat(ordered(EventSort.PUBLISHED, SortDirection.ASC)).containsExactly("past", "upcoming", "now", "later");
    }

    @Test
    void sortsByNumberOfParticipantsBothWays() {
        assertThat(ordered(EventSort.PARTICIPANTS, SortDirection.DESC)).containsExactly("now", "upcoming", "later", "past");
        assertThat(ordered(EventSort.PARTICIPANTS, SortDirection.ASC)).containsExactly("past", "later", "upcoming", "now");
    }

    @Test
    void sortsByHowFullAndAlwaysPutsEventsWithoutCapacityLast() {
        assertThat(ordered(EventSort.FILL_RATE, SortDirection.DESC)).containsExactly("later", "upcoming", "past", "now");
        assertThat(ordered(EventSort.FILL_RATE, SortDirection.ASC)).containsExactly("past", "upcoming", "later", "now");
    }

    @Test
    void sortsByDistanceAndAlwaysPutsEventsWithoutCoordinatesLast() {
        assertThat(ordered(EventSort.DISTANCE, SortDirection.ASC)).containsExactly("upcoming", "later", "now", "past");
        assertThat(ordered(EventSort.DISTANCE, SortDirection.DESC)).containsExactly("now", "later", "upcoming", "past");
    }

    @Test
    void breaksTiesById() {
        jdbc.update("UPDATE events SET going_count = 2 WHERE title LIKE ?", tag + "%");
        List<String> ascending = ordered(EventSort.PARTICIPANTS, SortDirection.ASC);
        List<String> descending = ordered(EventSort.PARTICIPANTS, SortDirection.DESC);

        assertThat(ascending).containsExactly("upcoming", "later", "now", "past");
        assertThat(descending).isEqualTo(ascending);
    }

    private List<String> titles(Specification<Event> filter) {
        return repository.findAll(tagged().and(filter)).stream().map(this::untagged).toList();
    }

    private List<String> ordered(EventSort sort, SortDirection direction) {
        Specification<Event> ordering = EventSpecifications.orderedBy(sort, direction, CLUJ_LATITUDE, CLUJ_LONGITUDE);
        return repository.findAll(tagged().and(ordering)).stream().map(this::untagged).toList();
    }

    private Specification<Event> tagged() {
        return (event, query, builder) -> builder.like(event.get("title"), tag + "%");
    }

    private String untagged(Event event) {
        return event.getTitle().substring(tag.length());
    }

    private void insert(String title, EventCategory category, int startsInHours, int durationHours, String city,
                        Double latitude, Double longitude, Integer capacity, int going, int createdDaysAgo) {
        Instant startsAt = now.plus(startsInHours, ChronoUnit.HOURS);
        jdbc.update("""
                INSERT INTO events (title, category, starts_at, ends_at, city, location_name, latitude, longitude,
                                    capacity, going_count, organizer_id, created_at)
                VALUES (?, ?, ?, ?, ?, 'Somewhere', ?, ?, ?, ?, 1, ?)
                """, tag + title, category.name(), Timestamp.from(startsAt),
                Timestamp.from(startsAt.plus(durationHours, ChronoUnit.HOURS)), city, latitude, longitude, capacity,
                going, Timestamp.from(now.plus(createdDaysAgo, ChronoUnit.DAYS)));
    }
}
