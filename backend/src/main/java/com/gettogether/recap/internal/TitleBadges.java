package com.gettogether.recap.internal;

import com.gettogether.events.EventSummary;
import com.gettogether.recap.internal.RecapStats.CategoryStat;
import com.gettogether.shared.EventCategory;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

final class TitleBadges {

    static final int NIGHT_STARTS_AT_HOUR = 20;
    static final int MORNING_ENDS_AT_HOUR = 12;
    static final int SOCIAL_BUTTERFLY_SHARED_EVENTS = 5;
    static final int EXPLORER_CATEGORIES = 5;

    static final StatsTitle GETTING_STARTED =
            new StatsTitle("🌱", "Getting Started", "Keep going to events to discover your style");

    private static final List<TitleBadgeRule> RULES = List.of(
            TitleBadges::nightOwl,
            TitleBadges::earlyBird,
            TitleBadges::socialButterfly,
            TitleBadges::categoryLover,
            TitleBadges::explorer);

    private record CategoryTitle(String emoji, String name, String label) {
    }

    // Labels match CATEGORY_LABELS in the frontend's event.model.ts.
    private static final Map<EventCategory, CategoryTitle> CATEGORY_TITLES = new EnumMap<>(Map.of(
            EventCategory.MUSIC, new CategoryTitle("🎵", "Music Lover", "Music"),
            EventCategory.SPORTS, new CategoryTitle("⚽", "Sports Fan", "Sports"),
            EventCategory.ART, new CategoryTitle("🎨", "Art Lover", "Art"),
            EventCategory.FOOD, new CategoryTitle("🍕", "Foodie", "Food"),
            EventCategory.TECH, new CategoryTitle("💻", "Tech Geek", "Tech"),
            EventCategory.NIGHTLIFE, new CategoryTitle("🪩", "Party Animal", "Nightlife"),
            EventCategory.OUTDOORS, new CategoryTitle("🏕️", "Outdoor Explorer", "Outdoors"),
            EventCategory.EDUCATION, new CategoryTitle("📚", "Knowledge Seeker", "Education"),
            EventCategory.OTHER, new CategoryTitle("✨", "Curious Mind", "Other")));

    private TitleBadges() {
    }

    static StatsTitle pick(List<EventSummary> attendedEvents, RecapStats stats) {
        return RULES.stream()
                .flatMap(rule -> rule.match(attendedEvents, stats).stream())
                .findFirst()
                .orElse(GETTING_STARTED);
    }

    static Optional<StatsTitle> nightOwl(List<EventSummary> events, RecapStats stats) {
        long count = countStarting(events, hour -> hour >= NIGHT_STARTS_AT_HOUR);
        return isMajority(count, events.size())
                ? Optional.of(new StatsTitle("🦉", "Night Owl",
                        count + " of your " + events.size() + " events started after " + NIGHT_STARTS_AT_HOUR + ":00"))
                : Optional.empty();
    }

    static Optional<StatsTitle> earlyBird(List<EventSummary> events, RecapStats stats) {
        long count = countStarting(events, hour -> hour < MORNING_ENDS_AT_HOUR);
        return isMajority(count, events.size())
                ? Optional.of(new StatsTitle("🐦", "Early Bird",
                        count + " of your " + events.size() + " events started before " + MORNING_ENDS_AT_HOUR + ":00"))
                : Optional.empty();
    }

    static Optional<StatsTitle> socialButterfly(List<EventSummary> events, RecapStats stats) {
        EventBuddy buddy = stats.buddy();
        return buddy != null && buddy.sharedEvents() >= SOCIAL_BUTTERFLY_SHARED_EVENTS
                ? Optional.of(new StatsTitle("🦋", "Social Butterfly",
                        "You went to " + buddy.sharedEvents() + " events with " + buddy.name()))
                : Optional.empty();
    }

    static Optional<StatsTitle> categoryLover(List<EventSummary> events, RecapStats stats) {
        CategoryStat favorite = stats.favoriteCategory();
        if (favorite == null || !isMajority(favorite.events(), events.size())) {
            return Optional.empty();
        }
        CategoryTitle title = CATEGORY_TITLES.get(favorite.category());
        return Optional.of(new StatsTitle(title.emoji(), title.name(),
                favorite.events() + " of your " + events.size() + " events were " + title.label()));
    }

    static Optional<StatsTitle> explorer(List<EventSummary> events, RecapStats stats) {
        int categories = stats.categoryCounts().size();
        return categories >= EXPLORER_CATEGORIES
                ? Optional.of(new StatsTitle("🧭", "Explorer", "You tried " + categories + " different categories"))
                : Optional.empty();
    }

    private static long countStarting(List<EventSummary> events, Predicate<Integer> hourMatches) {
        return events.stream()
                .map(event -> event.startsAt().atZone(StatsCalculator.EVENTS_TIME_ZONE).getHour())
                .filter(hourMatches)
                .count();
    }

    private static boolean isMajority(long count, int total) {
        return count * 2 > total;
    }
}
