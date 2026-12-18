package com.teamflow.common.util;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Generates URL-safe lowercase slugs from workspace or resource names.
 */
public final class SlugUtils {

    private static final Pattern NON_ALPHANUMERIC = Pattern.compile("[^a-z0-9]+");
    private static final Pattern TRIM_DASHES = Pattern.compile("(^-+|-+$)");

    private SlugUtils() {
    }

    public static String toSlug(String input) {
        if (input == null || input.isBlank()) {
            return "workspace";
        }
        String normalized = Normalizer.normalize(input, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
        String dashed = NON_ALPHANUMERIC.matcher(normalized).replaceAll("-");
        String cleaned = TRIM_DASHES.matcher(dashed).replaceAll("");
        if (cleaned.isEmpty()) {
            return "workspace";
        }
        return cleaned.length() > 96 ? cleaned.substring(0, 96) : cleaned;
    }
}
