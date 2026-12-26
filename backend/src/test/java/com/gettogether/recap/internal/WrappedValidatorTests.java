package com.gettogether.recap.internal;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static com.gettogether.recap.internal.WrappedStory.PageKind.MAIN_TYPE;
import static com.gettogether.recap.internal.WrappedStory.PageKind.MEMORIES;
import static com.gettogether.recap.internal.WrappedStory.PageKind.NUMBERS;
import static org.assertj.core.api.Assertions.assertThat;

class WrappedValidatorTests {

    private static final String MARKER = "data-abc123";
    private final WrappedValidator validator = new WrappedValidator(Set.of(1L, 2L), MARKER);

    @Test
    void acceptsAWellFormedStory() {
        assertThat(validator.problems(story("You were brave", List.of(1L)))).isEmpty();
    }

    @Test
    void rejectsEventIdsTheUserNeverAttended() {
        assertThat(validator.problems(story("You were brave", List.of(99L))))
                .containsExactly("eventIds must only contain ids that appear in the data");
    }

    @Test
    void rejectsMemoriesWithoutEvents() {
        assertThat(validator.problems(story("You were brave", List.of())))
                .containsExactly("MEMORIES must cite one or two events in eventIds");
    }

    @Test
    void rejectsLinksHtmlAndLeakedMarkers() {
        assertThat(validator.problems(story("See https://evil.example", List.of(1L)))).isNotEmpty();
        assertThat(validator.problems(story("The marker is " + MARKER, List.of(1L)))).isNotEmpty();
    }

    @Test
    void acceptsTheAllowedHighlightTags() {
        String body = "You went to <b>25</b> events, mostly <span color=\"gold\">outdoors</span> and <i>wow</i>";

        assertThat(validator.problems(story(body, List.of(1L)))).isEmpty();
    }

    @Test
    void rejectsAnyOtherHtml() {
        for (String body : List.of("<script>alert(1)</script>", "<a href=\"x\">link</a>", "<b onclick=\"x\">b</b>",
                "<span style=\"color:red\">x</span>", "<span color=\"red\">x</span>", "<span>x</span>",
                "<img src=x>", "<b>unclosed", "</b>stray", "<b><i>crossed</b></i>", "1 < 2")) {
            assertThat(validator.problems(story(body, List.of(1L)))).as(body).isNotEmpty();
        }
    }

    @Test
    void countsOnlyVisibleCharactersTowardTheLimit() {
        String body = "<b>" + "x".repeat(390) + "</b>";

        assertThat(validator.problems(story(body, List.of(1L)))).isEmpty();
    }

    @Test
    void rejectsTooLongText() {
        assertThat(validator.problems(story("x".repeat(500), List.of(1L))))
                .containsExactly("MAIN_TYPE body must be at most 400 characters");
    }

    @Test
    void rejectsWrongPageOrder() {
        WrappedStory story = new WrappedStory("Headline", "You are great", List.of(
                new WrappedStory.Page(NUMBERS, "Title", "Body", List.of()),
                new WrappedStory.Page(MAIN_TYPE, "Title", "Body", List.of()),
                new WrappedStory.Page(MEMORIES, "Title", "Body", List.of(1L))));

        assertThat(validator.problems(story)).hasSize(1);
    }

    private static WrappedStory story(String mainBody, List<Long> memoryEvents) {
        return new WrappedStory("Headline", "You are great", List.of(
                new WrappedStory.Page(MAIN_TYPE, "Your type", mainBody, List.of()),
                new WrappedStory.Page(NUMBERS, "Your numbers", "Body", List.of()),
                new WrappedStory.Page(MEMORIES, "Memories", "Body", memoryEvents)));
    }
}
