package com.gettogether.recap.internal;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import java.util.List;

/** What the model writes. Its JSON schema is sent to the model and used to validate the answer. */
record WrappedStory(
        @JsonPropertyDescription("A short punchy headline for the whole year, at most 80 characters")
        String headline,
        @JsonPropertyDescription("One sentence describing the user's personality this year, in the second person, "
                + "at most 160 characters")
        String personality,
        @JsonPropertyDescription("Exactly three pages, in the order MAIN_TYPE, NUMBERS, MEMORIES")
        List<Page> pages) {

    enum PageKind {
        MAIN_TYPE,
        NUMBERS,
        MEMORIES
    }

    record Page(
            @JsonPropertyDescription("MAIN_TYPE, NUMBERS or MEMORIES")
            PageKind kind,
            @JsonPropertyDescription("Page title, at most 60 characters")
            String title,
            @JsonPropertyDescription("Page text in the second person, at most 400 visible characters; key facts may be wrapped "
                    + "in <b>, <i> or <span color=\"gold|coral|mint|sky|pink\"> tags")
            String body,
            @JsonPropertyDescription("Ids of the events mentioned on the page: empty unless the page is MEMORIES, "
                    + "then one or two ids copied from the data")
            List<Long> eventIds) {
    }
}
