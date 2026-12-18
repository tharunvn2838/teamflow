package com.teamflow.comment;

import com.teamflow.common.exception.BusinessException;
import org.springframework.http.HttpStatus;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sanitizes Markdown comment text against XSS vectors and extracts stable @[Name](uuid) mentions.
 */
public final class MentionSanitizer {

    private static final Pattern MENTION_TOKEN_PATTERN =
            Pattern.compile("@\\[[^\\]\\r\\n]{1,120}\\]\\(([0-9a-fA-F-]{36})\\)");

    private static final Pattern SCRIPT_BLOCK_PATTERN =
            Pattern.compile("(?is)<\\s*(script|iframe|object|embed|style)[^>]*>.*?<\\s*/\\s*\\1\\s*>");
    private static final Pattern HTML_TAG_PATTERN =
            Pattern.compile("(?is)<[^>]+>");
    private static final Pattern UNSAFE_URI_PATTERN =
            Pattern.compile("(?i)(javascript|vbscript|data)\\s*:");

    private MentionSanitizer() {
    }

    public static String sanitizeBody(String rawBody) {
        if (rawBody == null) {
            throw new BusinessException("Comment body cannot be empty", HttpStatus.BAD_REQUEST, "INVALID_COMMENT");
        }
        String cleaned = SCRIPT_BLOCK_PATTERN.matcher(rawBody).replaceAll("");
        cleaned = HTML_TAG_PATTERN.matcher(cleaned).replaceAll("");
        cleaned = UNSAFE_URI_PATTERN.matcher(cleaned).replaceAll("blocked:");
        cleaned = cleaned.trim();
        if (cleaned.isEmpty()) {
            throw new BusinessException("Comment body cannot be empty after sanitization",
                    HttpStatus.BAD_REQUEST, "INVALID_COMMENT");
        }
        return cleaned;
    }

    public static Set<UUID> extractMentionedUserIds(String body, List<UUID> explicitIds) {
        Set<UUID> ids = new LinkedHashSet<>();
        if (explicitIds != null) {
            for (UUID id : explicitIds) {
                if (id != null) {
                    ids.add(id);
                }
            }
        }
        if (body != null) {
            Matcher matcher = MENTION_TOKEN_PATTERN.matcher(body);
            while (matcher.find()) {
                try {
                    ids.add(UUID.fromString(matcher.group(1)));
                } catch (IllegalArgumentException ignored) {
                    // Ignore malformed UUID token text
                }
            }
        }
        return ids;
    }
}
