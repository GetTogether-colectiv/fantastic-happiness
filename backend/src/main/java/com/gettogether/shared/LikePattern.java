package com.gettogether.shared;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Makes user text safe to put inside a SQL LIKE pattern, so that %, _ and the escape character itself are
 * matched literally. The query must declare {@link #ESCAPE} as its escape character.
 */
public final class LikePattern {

    public static final char ESCAPE = '\\';

    private static final Pattern WILDCARD = Pattern.compile("[\\\\%_]");

    private LikePattern() {
    }

    public static String escape(String text) {
        return WILDCARD.matcher(text).replaceAll(match -> Matcher.quoteReplacement(ESCAPE + match.group()));
    }
}
