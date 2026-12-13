package com.gettogether.recap.internal;

import com.gettogether.shared.EventCategory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static com.gettogether.recap.internal.TitleTestEvents.AFTERNOON;
import static org.assertj.core.api.Assertions.assertThat;

class PhilusTitlesTests {

    private final TitleTestEvents attended = new TitleTestEvents();

    @ParameterizedTest
    @CsvSource({
            "MUSIC, MELOMANIAC, Melomaniac",
            "SPORTS, SPORTS_ENTHUSIAST, Sports Enthusiast",
            "ART, AESTHETICIAN, Aesthetician",
            "FOOD, FOODIE, Foodie",
            "TECH, TECH_GEEK, Tech Geek",
            "NIGHTLIFE, PARTY_ANIMAL, Party Animal",
            "OUTDOORS, OUTDOOR_EXPLORER, Outdoor Explorer",
            "EDUCATION, KNOWLEDGE_SEEKER, Knowledge Seeker",
            "OTHER, CURIOUS_MIND, Curious Mind"})
    void namesTheUserAfterTheirMostAttendedCategory(EventCategory category, String type, String name) {
        attended.add(3, category, AFTERNOON).add(1, EventCategory.OTHER == category
                ? EventCategory.MUSIC : EventCategory.OTHER, AFTERNOON);

        StatsTitle title = PhilusTitles.pick(attended.stats(0));

        assertThat(title.type()).isEqualTo(type);
        assertThat(title.name()).isEqualTo(name);
    }

    @Test
    void explainsTheTitle() {
        attended.add(3, EventCategory.OUTDOORS, AFTERNOON).add(2, EventCategory.SPORTS, AFTERNOON);

        assertThat(PhilusTitles.pick(attended.stats(0)).reason())
                .isEqualTo("Outdoors is your top category (3 of your 5 events)");
    }

    @Test
    void breaksATieBetweenTwoFavoritesByTheMostRecentEvent() {
        attended.add(2, EventCategory.MUSIC, AFTERNOON).add(2, EventCategory.ART, AFTERNOON);

        assertThat(PhilusTitles.pick(attended.stats(0)).type()).isEqualTo("AESTHETICIAN");
    }

    @Test
    void isACuriousMindWithThreeOrMoreTiedFavorites() {
        attended.add(2, EventCategory.MUSIC, AFTERNOON)
                .add(2, EventCategory.ART, AFTERNOON)
                .add(2, EventCategory.FOOD, AFTERNOON)
                .add(1, EventCategory.TECH, AFTERNOON);

        assertThat(PhilusTitles.pick(attended.stats(0)))
                .isEqualTo(new StatsTitle("CURIOUS_MIND", "Curious Mind", "3 categories are tied for your favorite"));
    }
}
