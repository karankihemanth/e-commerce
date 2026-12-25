package com.banglestore.banglestorebackend.util;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

public final class InputSanitizer {

    private static final Pattern CONTROL_CHARS = Pattern.compile("[\\p{Cntrl}&&[^\n\r\t]]");
    private static final Pattern SINGLE_LINE_CONTROL = Pattern.compile("[\\p{Cntrl}]");
    private static final Pattern MULTI_SPACE = Pattern.compile("[ \\t\\x0B\\f\\r]+");

    private InputSanitizer() {
    }

    /**
     * Normalizes Unicode and strips non-printable control chars while preserving
     * legitimate punctuation and newlines for product descriptions and craft notes.
     */
    public static String sanitizeMultiline(String raw) {
        if (raw == null) {
            return null;
        }
        String normalized = Normalizer.normalize(raw, Normalizer.Form.NFKC);
        normalized = normalized.replace("\u0000", "");
        normalized = CONTROL_CHARS.matcher(normalized).replaceAll("");
        normalized = normalized.replace("\r\n", "\n").replace("\r", "\n");
        return normalized.trim();
    }

    /**
     * Cleans single-line user fields (names, addresses, search queries, titles)
     * without stripping valid punctuation (e.g. apostrophes, hyphens, ampersands).
     */
    public static String sanitizeSingleLine(String raw) {
        if (raw == null) {
            return null;
        }
        String normalized = Normalizer.normalize(raw, Normalizer.Form.NFKC);
        normalized = normalized.replace("\u0000", "");
        normalized = SINGLE_LINE_CONTROL.matcher(normalized).replaceAll(" ");
        return MULTI_SPACE.matcher(normalized).replaceAll(" ").trim();
    }

    public static String normalizeEmail(String raw) {
        String cleaned = sanitizeSingleLine(raw);
        return cleaned == null ? null : cleaned.toLowerCase(Locale.ROOT);
    }

    public static String normalizePhone(String raw) {
        String cleaned = sanitizeSingleLine(raw);
        if (cleaned == null) {
            return null;
        }
        return cleaned.replaceAll("[\\s()-]", "");
    }

    public static String normalizeCountryCode(String raw) {
        String cleaned = sanitizeSingleLine(raw);
        return cleaned == null ? "IN" : cleaned.toUpperCase(Locale.ROOT);
    }

    /**
     * Produces a safe filename base from a product/image label, preventing
     * path separators, dots, and unsafe characters.
     */
    public static String sanitizeFileBaseName(String raw) {
        String cleaned = sanitizeSingleLine(raw);
        if (cleaned == null || cleaned.isBlank()) {
            return "bangle";
        }
        int lastDot = cleaned.lastIndexOf('.');
        if (lastDot > 0) {
            cleaned = cleaned.substring(0, lastDot);
        }
        String slug = cleaned.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
        if (slug.isBlank()) {
            return "bangle";
        }
        return slug.length() > 60 ? slug.substring(0, 60) : slug;
    }

    public static boolean hasPathTraversal(String raw) {
        return raw != null && (raw.contains("..") || raw.contains("/") || raw.contains("\\") || raw.contains("\u0000"));
    }
}
