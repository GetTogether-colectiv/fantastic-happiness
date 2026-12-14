package com.gettogether.shared;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class GeoUtilsTests {

    @Test
    void measuresTheGreatCircleDistance() {
        assertThat(GeoUtils.haversineKm(46.77, 23.59, 46.77, 23.59)).isZero();
        assertThat(GeoUtils.haversineKm(46.0, 23.0, 47.0, 23.0)).isCloseTo(111.19, within(0.01));
        assertThat(GeoUtils.haversineKm(46.7712, 23.6236, 44.4268, 26.1025)).isCloseTo(324.0, within(2.0));
    }

    @Test
    void walksFiveKilometresAnHourRoundingUpToWholeMinutes() {
        assertThat(GeoUtils.walkingMinutes(0)).isZero();
        assertThat(GeoUtils.walkingMinutes(0.9)).isEqualTo(11);
        assertThat(GeoUtils.walkingMinutes(1.0)).isEqualTo(12);
        assertThat(GeoUtils.walkingMinutes(5.0)).isEqualTo(60);
    }
}
