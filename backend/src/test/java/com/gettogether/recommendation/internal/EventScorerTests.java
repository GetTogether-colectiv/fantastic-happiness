package com.gettogether.recommendation.internal;

import com.gettogether.shared.EventCategory;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class EventScorerTests {

    private static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");
    private static final Instant IN_ONE_DAY = NOW.plus(Duration.ofDays(1));
    private static final Instant IN_TEN_DAYS = NOW.plus(Duration.ofDays(10));
    private static final long EVENT_ID = 7L;

    @Test
    void awardsThreePointsForAPreferredCategory() {
        EventScorer scorer = new EventScorer(Set.of(EventCategory.MUSIC), Set.of(), NOW);

        assertThat(scorer.score(EVENT_ID, EventCategory.MUSIC, IN_TEN_DAYS)).isEqualTo(3);
        assertThat(scorer.matchesCategory(EventCategory.MUSIC)).isTrue();
    }

    @Test
    void awardsNothingForACategoryTheUserDidNotPick() {
        EventScorer scorer = new EventScorer(Set.of(EventCategory.MUSIC), Set.of(), NOW);

        assertThat(scorer.score(EVENT_ID, EventCategory.FOOD, IN_TEN_DAYS)).isZero();
        assertThat(scorer.matchesCategory(EventCategory.FOOD)).isFalse();
    }

    @Test
    void awardsTwoPointsOnlyToEventsWithAFriendGoing() {
        EventScorer scorer = new EventScorer(Set.of(), Set.of(EVENT_ID), NOW);

        assertThat(scorer.score(EVENT_ID, EventCategory.FOOD, IN_TEN_DAYS)).isEqualTo(2);
        assertThat(scorer.score(EVENT_ID + 1, EventCategory.FOOD, IN_TEN_DAYS)).isZero();
    }

    @Test
    void awardsOnePointWhenTheEventStartsWithinThreeDays() {
        EventScorer scorer = new EventScorer(Set.of(), Set.of(), NOW);

        assertThat(scorer.score(EVENT_ID, EventCategory.FOOD, IN_ONE_DAY)).isEqualTo(1);
        assertThat(scorer.score(EVENT_ID, EventCategory.FOOD, IN_TEN_DAYS)).isZero();
    }

    @Test
    void addsUpAllThreeReasons() {
        EventScorer scorer = new EventScorer(Set.of(EventCategory.MUSIC), Set.of(EVENT_ID), NOW);

        assertThat(scorer.score(EVENT_ID, EventCategory.MUSIC, IN_ONE_DAY)).isEqualTo(6);
    }

    @Test
    void countsBothEdgesOfTheThreeDayWindowAndNothingOutsideIt() {
        EventScorer scorer = new EventScorer(Set.of(), Set.of(), NOW);
        Instant windowEnd = NOW.plus(Duration.ofDays(3));

        assertThat(scorer.score(EVENT_ID, EventCategory.FOOD, NOW)).isEqualTo(1);
        assertThat(scorer.score(EVENT_ID, EventCategory.FOOD, windowEnd)).isEqualTo(1);
        assertThat(scorer.score(EVENT_ID, EventCategory.FOOD, windowEnd.plusSeconds(1))).isZero();
        assertThat(scorer.score(EVENT_ID, EventCategory.FOOD, NOW.minusSeconds(1))).isZero();
    }
}