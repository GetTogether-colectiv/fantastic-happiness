package com.gettogether.recap.internal;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The few tags the model may use to highlight facts: {@code <b>}, {@code <i>} and
 * {@code <span color="gold">} with a color from {@link #COLORS}. Everything else with angle brackets is rejected.
 */
final class WrappedMarkup {

    static final Set<String> COLORS = Set.of("gold", "coral", "mint", "sky", "pink");
    private static final String SPAN = "span";
    private static final Pattern TAG = Pattern.compile("<(/?)(b|i|span)(?: color=\"([a-z]+)\")?>");

    private WrappedMarkup() {
    }

    static boolean isValid(String text) {
        Deque<String> open = new ArrayDeque<>();
        Matcher matcher = TAG.matcher(text);
        while (matcher.find()) {
            boolean closing = !matcher.group(1).isEmpty();
            String name = matcher.group(2);
            String color = matcher.group(3);
            if (closing) {
                if (color != null || !name.equals(open.poll())) {
                    return false;
                }
            } else {
                if (name.equals(SPAN) != (color != null) || (color != null && !COLORS.contains(color))) {
                    return false;
                }
                open.push(name);
            }
        }
        return open.isEmpty() && !visibleText(text).matches("(?s).*[<>].*");
    }

    static String visibleText(String text) {
        return TAG.matcher(text).replaceAll("");
    }
}
