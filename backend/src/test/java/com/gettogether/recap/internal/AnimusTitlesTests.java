package com.gettogether.recap.internal;

import com.gettogether.shared.EventCategory;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;

import static com.gettogether.recap.internal.TitleTestEvents.AFTERNOON;
import static com.gettogether.recap.internal.TitleTestEvents.MORNING;
import static com.gettogether.recap.internal.TitleTestEvents.NIGHT;
import static org.assertj.core.api.Assertions.assertThat;

class AnimusTitlesTests {

    private final TitleTestEvents attended = new TitleTestEvents();

    private TitleTestEvents neutral() {
        return attended.add(1, EventCategory.MUSIC, AFTERNOON)
                .add(1, EventCategory.ART, AFTERNOON)
                .add(1, EventCategory.FOOD, AFTERNOON)
                .add(1, EventCategory.TECH, AFTERNOON);
    }

    @Test
    void nightOwlWhenMostEventsStartAtOrAfter20() {
        neutral().add(5, EventCategory.MUSIC, NIGHT);

        assertThat(AnimusTitles.pick(attended.events, attended.stats(5))).isEqualTo(
                new StatsTitle("NIGHT_OWL", "Night Owl", "5 of your 9 events started at or after 20:00"));
    }

    @Test
    void halfIsNotMost() {
        neutral().add(4, EventCategory.MUSIC, NIGHT);

        assertThat(AnimusTitles.nightOwl(attended.events, attended.stats(4))).isEmpty();
    }

    @Test
    void earlyBirdWhenMostEventsStartAtOrBefore12() {
        neutral().add(4, EventCategory.MUSIC, MORNING).add(1, EventCategory.MUSIC, LocalTime.NOON);

        assertThat(AnimusTitles.pick(attended.events, attended.stats(5))).isEqualTo(
                new StatsTitle("EARLY_BIRD", "Early Bird", "5 of your 9 events started at or before 12:00"));
    }

    @Test
    void lonelyWolfUnder30PercentWithFriends() {
        neutral().add(6, EventCategory.MUSIC, AFTERNOON);

        assertThat(AnimusTitles.pick(attended.events, attended.stats(2))).isEqualTo(
                new StatsTitle("LONELY_WOLF", "Lonely Wolf", "Only 2 of your 10 events had a friend going"));
        assertThat(AnimusTitles.lonelyWolf(attended.events, attended.stats(3))).isEmpty();
    }

    @Test
    void explorerAfterEveryCategory() {
        for (EventCategory category : EventCategory.values()) {
            attended.add(1, category, AFTERNOON);
        }

        assertThat(AnimusTitles.pick(attended.events, attended.stats(9))).isEqualTo(
                new StatsTitle("EXPLORER", "Explorer", "You went to events in all 9 categories"));
    }

    @Test
    void anchoredWithAtMostThreeCategories() {
        attended.add(2, EventCategory.MUSIC, AFTERNOON)
                .add(2, EventCategory.ART, AFTERNOON)
                .add(2, EventCategory.FOOD, AFTERNOON);

        assertThat(AnimusTitles.pick(attended.events, attended.stats(3))).isEqualTo(
                new StatsTitle("ANCHORED", "Anchored", "You stick to 3 categories"));
    }

    @Test
    void socialButterflyOver90PercentWithFriends() {
        neutral().add(7, EventCategory.MUSIC, AFTERNOON);

        assertThat(AnimusTitles.pick(attended.events, attended.stats(11))).isEqualTo(
                new StatsTitle("SOCIAL_BUTTERFLY", "Social Butterfly", "11 of your 11 events had a friend going"));
        assertThat(AnimusTitles.socialButterfly(attended.events, attended.stats(10))).isPresent();
    }

    @Test
    void exactly90PercentIsNotASocialButterfly() {
        neutral().add(6, EventCategory.MUSIC, AFTERNOON);

        assertThat(AnimusTitles.socialButterfly(attended.events, attended.stats(9))).isEmpty();
    }

    @Test
    void enigmaticCharacterWhenNoRuleMatches() {
        neutral();

        assertThat(AnimusTitles.pick(attended.events, attended.stats(2))).isEqualTo(AnimusTitles.ENIGMATIC_CHARACTER);
    }

    @Test
    void checksTheRulesInTheAgreedOrder() {
        attended.add(3, EventCategory.MUSIC, NIGHT);
        assertThat(AnimusTitles.pick(attended.events, attended.stats(0)).type()).isEqualTo("NIGHT_OWL");

        attended.events.clear();
        attended.add(3, EventCategory.MUSIC, AFTERNOON);
        assertThat(AnimusTitles.pick(attended.events, attended.stats(0)).type()).isEqualTo("LONELY_WOLF");


        assertThat(AnimusTitles.pick(attended.events, attended.stats(3)).type()).isEqualTo("ANCHORED");
    }
}
