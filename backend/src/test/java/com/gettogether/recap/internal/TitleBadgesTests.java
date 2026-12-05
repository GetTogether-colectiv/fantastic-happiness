package com.gettogether.recap.internal;

import com.gettogether.events.EventSummary;
import com.gettogether.participation.ParticipationStatus;
import com.gettogether.shared.EventCategory;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class TitleBadgesTests {

    private static final LocalDate FIRST_DAY = LocalDate.of(2026, 11, 1);
    private static final LocalTime MORNING = LocalTime.of(10, 0);
    private static final LocalTime AFTERNOON = LocalTime.of(15, 0);
    private static final LocalTime NIGHT = LocalTime.of(20, 0);
    private static final EventBuddy ANA_5_EVENTS = new EventBuddy(2L, "Ana", null, 5);

    private final List<EventSummary> events = new ArrayList<>();

    @Test
    void nightOwlWhenMostEventsStartAtOrAfter20() {
        add(3, EventCategory.MUSIC, NIGHT);
        add(2, EventCategory.SPORTS, AFTERNOON);

        assertThat(pick(null)).isEqualTo(new StatsTitle("🦉", "Night Owl", "3 of your 5 events started after 20:00"));
    }

    @Test
    void halfIsNotOverHalf() {
        add(2, EventCategory.MUSIC, NIGHT);
        add(2, EventCategory.SPORTS, AFTERNOON);

        assertThat(TitleBadges.nightOwl(events, stats(null))).isEmpty();
    }

    @Test
    void earlyBirdWhenMostEventsStartBefore12() {
        add(3, EventCategory.MUSIC, MORNING);
        add(2, EventCategory.SPORTS, AFTERNOON);

        assertThat(pick(null)).isEqualTo(new StatsTitle("🐦", "Early Bird", "3 of your 5 events started before 12:00"));
    }

    @Test
    void socialButterflyWithABuddyFromFiveSharedEvents() {
        add(2, EventCategory.MUSIC, AFTERNOON);
        add(2, EventCategory.SPORTS, AFTERNOON);
        add(1, EventCategory.ART, AFTERNOON);

        assertThat(pick(ANA_5_EVENTS))
                .isEqualTo(new StatsTitle("🦋", "Social Butterfly", "You went to 5 events with Ana"));
        assertThat(TitleBadges.socialButterfly(events, stats(new EventBuddy(2L, "Ana", null, 4)))).isEmpty();
    }

    @Test
    void categoryLoverWhenMostEventsAreInOneCategory() {
        add(3, EventCategory.OUTDOORS, AFTERNOON);
        add(2, EventCategory.SPORTS, AFTERNOON);

        assertThat(pick(null))
                .isEqualTo(new StatsTitle("🏕️", "Outdoor Explorer", "3 of your 5 events were Outdoors"));
    }

    @Test
    void everyCategoryHasALoverTitle() {
        for (EventCategory category : EventCategory.values()) {
            events.clear();
            add(3, category, AFTERNOON);

            assertThat(TitleBadges.categoryLover(events, stats(null))).as(category.name()).isPresent();
        }
    }

    @Test
    void explorerWithFiveDifferentCategories() {
        add(1, EventCategory.MUSIC, AFTERNOON);
        add(1, EventCategory.SPORTS, AFTERNOON);
        add(1, EventCategory.ART, AFTERNOON);
        add(1, EventCategory.FOOD, AFTERNOON);
        add(1, EventCategory.TECH, AFTERNOON);

        assertThat(pick(null)).isEqualTo(new StatsTitle("🧭", "Explorer", "You tried 5 different categories"));
    }

    @Test
    void gettingStartedWhenNoRuleMatches() {
        add(2, EventCategory.MUSIC, AFTERNOON);
        add(2, EventCategory.SPORTS, AFTERNOON);

        assertThat(pick(null)).isEqualTo(TitleBadges.GETTING_STARTED);
    }

    @Test
    void gettingStartedWithoutEvents() {
        assertThat(pick(null)).isEqualTo(TitleBadges.GETTING_STARTED);
    }

    @Test
    void theFirstMatchingRuleWins() {
        // Night Owl, Social Butterfly and Music Lover all match: Night Owl comes first.
        add(5, EventCategory.MUSIC, NIGHT);

        assertThat(pick(ANA_5_EVENTS).name()).isEqualTo("Night Owl");
    }

    private StatsTitle pick(EventBuddy buddy) {
        return TitleBadges.pick(events, stats(buddy));
    }

    private RecapStats stats(EventBuddy buddy) {
        return StatsCalculator.calculate(events, Map.of(), Map.<ParticipationStatus, Long>of(), buddy);
    }

    private void add(int count, EventCategory category, LocalTime localStart) {
        for (int i = 0; i < count; i++) {
            Instant start = FIRST_DAY.plusDays(events.size()).atTime(localStart)
                    .atZone(StatsCalculator.EVENTS_TIME_ZONE).toInstant();
            long id = events.size() + 1L;
            events.add(new EventSummary(id, "Event " + id, category, start, start.plus(Duration.ofHours(2)),
                    "Cluj-Napoca", "Form Space", null, null, null, null, 0));
        }
    }
}
