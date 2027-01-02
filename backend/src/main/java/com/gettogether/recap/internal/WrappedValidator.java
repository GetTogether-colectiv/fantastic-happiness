package com.gettogether.recap.internal;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** Rules the model's answer must follow beyond its JSON shape. The problems are sent back to the model. */
record WrappedValidator(Set<Long> allowedEventIds, String marker) {

    private static final int MAX_HEADLINE_LENGTH = 80;
    private static final int MAX_PERSONALITY_LENGTH = 160;
    private static final int MAX_TITLE_LENGTH = 60;
    private static final int MAX_BODY_LENGTH = 400;
    private static final int MAX_CITED_EVENTS = 2;
    private static final List<WrappedStory.PageKind> PAGE_ORDER = List.of(WrappedStory.PageKind.values());
    private static final Pattern FORBIDDEN_TEXT = Pattern.compile("(?i)https?://|www\\.|`|\\*\\*|\\]\\(");

    List<String> problems(WrappedStory story) {
        List<String> problems = new ArrayList<>();
        checkText("headline", story.headline(), MAX_HEADLINE_LENGTH, problems);
        checkText("personality", story.personality(), MAX_PERSONALITY_LENGTH, problems);
        List<WrappedStory.Page> pages = story.pages();
        if (pages == null || !pages.stream().map(WrappedStory.Page::kind).toList().equals(PAGE_ORDER)) {
            problems.add("there must be exactly three pages, in the order MAIN_TYPE, NUMBERS, MEMORIES");
            return problems;
        }
        for (WrappedStory.Page page : pages) {
            checkText(page.kind() + " title", page.title(), MAX_TITLE_LENGTH, problems);
            checkText(page.kind() + " body", page.body(), MAX_BODY_LENGTH, problems);
            checkEventIds(page, problems);
        }
        return problems;
    }

    private void checkEventIds(WrappedStory.Page page, List<String> problems) {
        List<Long> ids = page.eventIds() == null ? List.of() : page.eventIds();
        if (page.kind() != WrappedStory.PageKind.MEMORIES) {
            if (!ids.isEmpty()) {
                problems.add(page.kind() + " must have empty eventIds");
            }
            return;
        }
        if (ids.isEmpty() || ids.size() > MAX_CITED_EVENTS) {
            problems.add("MEMORIES must cite one or two events in eventIds");
        }
        if (!allowedEventIds.containsAll(ids)) {
            problems.add("eventIds must only contain ids that appear in the data");
        }
    }

    private void checkText(String field, String text, int maxLength, List<String> problems) {
        if (text == null || text.isBlank()) {
            problems.add(field + " must not be empty");
            return;
        }
        if (WrappedMarkup.visibleText(text).length() > maxLength) {
            problems.add(field + " must be at most " + maxLength + " characters");
        }
        if (!WrappedMarkup.isValid(text)) {
            problems.add(field + " may only use properly closed <b>, <i> and <span color=\"...\"> tags with the allowed colors");
        }
        if (FORBIDDEN_TEXT.matcher(text).find() || text.contains(marker)) {
            problems.add(field + " must not contain URLs, code or markdown");
        }
    }
}
