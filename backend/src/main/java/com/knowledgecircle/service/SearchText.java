package com.knowledgecircle.service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Text helpers for smart search and related questions.
 * Text is lowercased, separators become spaces, and repeated spaces are removed.
 */
public final class SearchText {

    private static final Set<String> STOP_WORDS = Set.of(
            "a", "an", "and", "are", "as", "at", "be", "but", "by", "can", "could", "did",
            "do", "does", "for", "from", "had", "has", "have", "how", "i", "if", "in",
            "into", "is", "it", "me", "my", "no", "not", "of", "on", "or", "our", "should",
            "so", "than", "that", "the", "their", "them", "then", "there", "these", "they",
            "this", "to", "was", "we", "were", "what", "when", "where", "which", "who",
            "why", "will", "with", "would", "you", "your");

    private SearchText() {
    }

    /**
     * Lowercases the text and turns every character that is not a letter or digit
     * into one space. Repeated spaces and spaces at the ends are removed.
     */
    public static String normalize(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }

        String lower = text.toLowerCase(Locale.ROOT);
        StringBuilder result = new StringBuilder(lower.length());
        boolean separatorSeen = false;
        for (int i = 0; i < lower.length(); i++) {
            char current = lower.charAt(i);
            if (Character.isLetterOrDigit(current)) {
                if (separatorSeen && result.length() > 0) {
                    result.append(' ');
                }
                result.append(current);
                separatorSeen = false;
            } else {
                separatorSeen = true;
            }
        }
        return result.toString();
    }

    /** Normalized text without spaces, so "data base" and "database" look equal. */
    public static String compact(String text) {
        return normalize(text).replace(" ", "");
    }

    /** Words of the normalized text. */
    public static List<String> tokens(String text) {
        String normalized = normalize(text);
        if (normalized.isEmpty()) {
            return List.of();
        }
        return List.of(normalized.split(" "));
    }

    /**
     * Words that carry meaning: common stop words are removed.
     * If the text has only stop words, all words are returned.
     */
    public static List<String> keywords(String text) {
        List<String> tokens = tokens(text);
        if (tokens.isEmpty()) {
            return List.of();
        }
        List<String> meaningful = tokens.stream()
                .filter(token -> !STOP_WORDS.contains(token))
                .toList();
        return meaningful.isEmpty() ? tokens : meaningful;
    }

    /** Meaningful keywords without duplicates, in their original order. */
    public static List<String> distinctKeywords(String text) {
        return new ArrayList<>(new LinkedHashSet<>(keywords(text)));
    }

    /** True when one keyword matches a word in full or in part, or the compact text. */
    public static boolean matches(String keyword, List<String> tokens, String compactText) {
        if (keyword.isEmpty()) {
            return false;
        }
        for (String token : tokens) {
            if (token.contains(keyword)) {
                return true;
            }
        }
        return compactText.contains(keyword);
    }
}
