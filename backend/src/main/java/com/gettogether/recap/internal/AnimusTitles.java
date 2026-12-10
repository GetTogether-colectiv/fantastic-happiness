package com.gettogether.recap.internal;

import com.gettogether.events.EventSummary;
import com.gettogether.shared.EventCategory;

import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

final class AnimusTitles {

    static final LocalTime NIGHT_STARTS_AT = LocalTime.of(20, 0);
    static final LocalTime MORNING_ENDS_AT = LocalTime.NOON;
    static final int LONELY_WOLF_BELOW_PERCENT = 30;
    static final int SOCIAL_BUTTERFLY_ABOVE_PERCENT = 90;
    static final int ANCHORED_MAX_CATEGORIES = 3;

    static final StatsTitle ENIGMATIC_CHARACTER =
            new StatsTitle("ENIGMATIC_CHARACTER", "Enigmatic Character", "Your habits are hard to pin down");

    private static final List<TitleBadgeRule> RULES = List.of(
            AnimusTitles::nightOwl,
            AnimusTitles::earlyBird,
            AnimusTitles::lonelyWolf,
            AnimusTitles::explorer,
            AnimusTitles::anchored,
            AnimusTitles::socialButterfly);

    private AnimusTitles() {
    }

    static StatsTitle pick(List<EventSummary> attendedEvents, RecapStats stats) {
        return RULES.stream()
                .flatMap(rule -> rule.match(attendedEvents, stats).stream())
                .findFirst()
                .orElse(ENIGMATIC_CHARACTER);
    }

    static Optional<StatsTitle> nightOwl(List<EventSummary> events, RecapStats stats) {
        long count = countStarting(events, time -> !time.isBefore(NIGHT_STARTS_AT));
        return isMajority(count, events.size())
                ? Optional.of(new StatsTitle("NIGHT_OWL", "Night Owl",
                        count + " of your " + events.size() + " events started at or after " + NIGHT_STARTS_AT))
                : Optional.empty();
    }

    static Optional<StatsTitle> earlyBird(List<EventSummary> events, RecapStats stats) {
        long count = countStarting(events, time -> !time.isAfter(MORNING_ENDS_AT));
        return isMajority(count, events.size())
                ? Optional.of(new StatsTitle("EARLY_BIRD", "Early Bird",
                        count + " of your " + events.size() + " events started at or before " + MORNING_ENDS_AT))
                : Optional.empty();
    }

    static Optional<StatsTitle> lonelyWolf(List<EventSummary> events, RecapStats stats) {
        return !events.isEmpty() && percentWithFriends(stats) < LONELY_WOLF_BELOW_PERCENT
                ? Optional.of(new StatsTitle("LONELY_WOLF", "Lonely Wolf",
                        "Only " + stats.eventsWithFriends() + " of your " + events.size()
                                + " events had a friend going"))
                : Optional.empty();
    }

    static Optional<StatsTitle> explorer(List<EventSummary> events, RecapStats stats) {
        int allCategories = EventCategory.values().length;
        return stats.categoryCounts().size() == allCategories
                ? Optional.of(new StatsTitle("EXPLORER", "Explorer",
                        "You went to events in all " + allCategories + " categories"))
                : Optional.empty();
    }

    static Optional<StatsTitle> anchored(List<EventSummary> events, RecapStats stats) {
        int categories = stats.categoryCounts().size();
        return categories > 0 && categories <= ANCHORED_MAX_CATEGORIES
                ? Optional.of(new StatsTitle("ANCHORED", "Anchored",
                        "You stick to " + categories + (categories == 1 ? " category" : " categories")))
                : Optional.empty();
    }

    static Optional<StatsTitle> socialButterfly(List<EventSummary> events, RecapStats stats) {
        return !events.isEmpty() && percentWithFriends(stats) > SOCIAL_BUTTERFLY_ABOVE_PERCENT
                ? Optional.of(new StatsTitle("SOCIAL_BUTTERFLY", "Social Butterfly",
                        stats.eventsWithFriends() + " of your " + events.size() + " events had a friend going"))
                : Optional.empty();
    }

    private static long countStarting(List<EventSummary> events, Predicate<LocalTime> startMatches) {
        return events.stream()
                .map(event -> event.startsAt().atZone(StatsCalculator.EVENTS_TIME_ZONE).toLocalTime())
                .filter(startMatches)
                .count();
    }


    private static boolean isMajority(long count, int total) {
        return count * 2 > total;
    }

    private static double percentWithFriends(RecapStats stats) {
        return stats.eventsWithFriends() * 100.0 / stats.eventsAttended();
    }
}
