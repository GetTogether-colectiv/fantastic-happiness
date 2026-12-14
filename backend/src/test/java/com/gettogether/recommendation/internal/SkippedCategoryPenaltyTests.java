package com.gettogether.recommendation.internal;

import com.gettogether.participation.CategorySwipeCounts;
import com.gettogether.shared.EventCategory;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class SkippedCategoryPenaltyTests {

    @Test
    void subtractsOnePointForEveryThreeSkipsAndCapsThePenaltyAtThree() {
        SkippedCategoryPenalty penalty = new SkippedCategoryPenalty(Set.of(), Map.of(
                EventCategory.MUSIC, counts(2, 0),
                EventCategory.SPORTS, counts(3, 0),
                EventCategory.ART, counts(8, 0),
                EventCategory.FOOD, counts(12, 0)));

        assertThat(penalty.score(EventCategory.MUSIC)).isZero();
        assertThat(penalty.score(EventCategory.SPORTS)).isEqualTo(-1);
        assertThat(penalty.score(EventCategory.ART)).isEqualTo(-2);
        assertThat(penalty.score(EventCategory.FOOD)).isEqualTo(-3);
    }

    @Test
    void ignoresThePenaltyForAPreferredCategoryWithARecentGoingSwipe() {
        SkippedCategoryPenalty penalty = new SkippedCategoryPenalty(Set.of(EventCategory.SPORTS), Map.of(
                EventCategory.SPORTS, counts(12, 1),
                EventCategory.MUSIC, counts(12, 1)));

        assertThat(penalty.score(EventCategory.SPORTS)).isZero();
        assertThat(penalty.score(EventCategory.MUSIC)).isEqualTo(-3);
    }

    @Test
    void stillPenalizesAPreferredCategoryWithoutARecentGoingSwipe() {
        SkippedCategoryPenalty penalty = new SkippedCategoryPenalty(Set.of(EventCategory.SPORTS),
                Map.of(EventCategory.SPORTS, counts(6, 0)));

        assertThat(penalty.score(EventCategory.SPORTS)).isEqualTo(-2);
        assertThat(penalty.score(EventCategory.TECH)).isZero();
    }

    private static CategorySwipeCounts counts(long notInterested, long going) {
        return new CategorySwipeCounts(notInterested, going);
    }
}
