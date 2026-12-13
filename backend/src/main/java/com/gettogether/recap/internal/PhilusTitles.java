package com.gettogether.recap.internal;

import com.gettogether.shared.EventCategory;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

final class PhilusTitles {

    static final int TOO_MANY_FAVORITES = 3;

    static final String CURIOUS_MIND = "CURIOUS_MIND";

    private record PhilusTitle(String type, String name) {
    }

    private static final Map<EventCategory, PhilusTitle> TITLES = new EnumMap<>(Map.of(
            EventCategory.MUSIC, new PhilusTitle("MELOMANIAC", "Melomaniac"),
            EventCategory.SPORTS, new PhilusTitle("SPORTS_ENTHUSIAST", "Sports Enthusiast"),
            EventCategory.ART, new PhilusTitle("AESTHETICIAN", "Aesthetician"),
            EventCategory.FOOD, new PhilusTitle("FOODIE", "Foodie"),
            EventCategory.TECH, new PhilusTitle("TECH_GEEK", "Tech Geek"),
            EventCategory.NIGHTLIFE, new PhilusTitle("PARTY_ANIMAL", "Party Animal"),
            EventCategory.OUTDOORS, new PhilusTitle("OUTDOOR_EXPLORER", "Outdoor Explorer"),
            EventCategory.EDUCATION, new PhilusTitle("KNOWLEDGE_SEEKER", "Knowledge Seeker"),
            EventCategory.OTHER, new PhilusTitle(CURIOUS_MIND, "Curious Mind")));

    private static final Map<EventCategory, String> LABELS = new EnumMap<>(Map.of(
            EventCategory.MUSIC, "Music",
            EventCategory.SPORTS, "Sports",
            EventCategory.ART, "Art",
            EventCategory.FOOD, "Food",
            EventCategory.TECH, "Tech",
            EventCategory.NIGHTLIFE, "Nightlife",
            EventCategory.OUTDOORS, "Outdoors",
            EventCategory.EDUCATION, "Education",
            EventCategory.OTHER, "Other"));

    private PhilusTitles() {
    }


    static StatsTitle pick(RecapStats stats) {
        List<Map.Entry<EventCategory, Long>> categories = List.copyOf(stats.categoryCounts().entrySet());
        if (categories.isEmpty()) {
            return new StatsTitle(CURIOUS_MIND, "Curious Mind", "Go to a few events to find your favorite kind");
        }
        long mostEvents = categories.getFirst().getValue();
        long tiedFavorites = categories.stream().filter(entry -> entry.getValue() == mostEvents).count();
        if (tiedFavorites >= TOO_MANY_FAVORITES) {
            return new StatsTitle(CURIOUS_MIND, "Curious Mind",
                    tiedFavorites + " categories are tied for your favorite");
        }
        EventCategory favorite = categories.getFirst().getKey();
        PhilusTitle title = TITLES.get(favorite);
        return new StatsTitle(title.type(), title.name(),
                LABELS.get(favorite) + " is your top category (" + mostEvents + " of your "
                        + stats.eventsAttended() + " events)");
    }
}
