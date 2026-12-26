package com.gettogether.recap.internal;

import java.text.Normalizer;
import java.util.regex.Pattern;

/** Cleans text written by other users before it is placed in a prompt. */
final class PromptSanitizer {

    private static final Pattern URL = Pattern.compile("(?i)(https?://|www\\.)\\S+");
    private static final Pattern INVISIBLE_OR_CONTROL = Pattern.compile("[\\p{Cntrl}\\p{Cf}]");
    private static final Pattern MARKUP = Pattern.compile("[<>`]");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private PromptSanitizer() {
    }

    static String clean(String text, int maxLength) {
        if (text == null) {
            return "";
        }
        String cleaned = Normalizer.normalize(text, Normalizer.Form.NFKC);
        cleaned = INVISIBLE_OR_CONTROL.matcher(cleaned).replaceAll(" ");
        cleaned = URL.matcher(cleaned).replaceAll(" ");
        cleaned = MARKUP.matcher(cleaned).replaceAll(" ");
        cleaned = WHITESPACE.matcher(cleaned).replaceAll(" ").trim();
        return cleaned.length() <= maxLength ? cleaned : cleaned.substring(0, maxLength).trim();
    }
}
