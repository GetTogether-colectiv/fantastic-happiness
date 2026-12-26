package com.gettogether.recommendation.internal;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class SimilarUsersBonusTests {

    @Test
    void addsOnePointPerSimilarUserAndCapsTheBonusAtThree() {
        SimilarUsersBonus bonus = new SimilarUsersBonus(Map.of(
                10L, List.of(101L),
                11L, List.of(101L, 102L),
                12L, List.of(101L, 102L, 103L, 104L)));

        assertThat(bonus.score(10L)).isEqualTo(1);
        assertThat(bonus.score(11L)).isEqualTo(2);
        assertThat(bonus.score(12L)).isEqualTo(3);
        assertThat(bonus.score(13L)).isZero();
    }

    @Test
    void keepsTheUncappedDistinctUserCountForTheCardHint() {
        SimilarUsersBonus bonus = new SimilarUsersBonus(
                Map.of(10L, List.of(101L, 102L, 103L, 104L, 104L)));

        assertThat(bonus.similarUsersGoing(10L)).isEqualTo(4);
        assertThat(bonus.score(10L)).isEqualTo(3);
    }
}
