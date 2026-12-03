package com.lostfound.daa;

import java.util.Objects;

/** A reusable literal pattern matched against UTF-16 code units. */
public final class KmpStringMatching {
    private final String pattern;
    private final int[] lps;

    /** Prepares a non-null pattern in O(m) time and O(m) space. */
    public KmpStringMatching(String pattern) {
        this.pattern = Objects.requireNonNull(pattern, "pattern");
        this.lps = buildLps(pattern);
    }

    static int[] buildLps(String pattern) {
        int[] lps = new int[pattern.length()];
        int prefixLength = 0;
        int index = 1;
        while (index < pattern.length()) {
            if (pattern.charAt(index) == pattern.charAt(prefixLength)) {
                prefixLength++;
                lps[index++] = prefixLength;
            } else if (prefixLength > 0) {
                prefixLength = lps[prefixLength - 1];
            } else {
                index++;
            }
        }
        return lps;
    }

    /** Scans a non-null text in O(n) time. An empty pattern matches any text. */
    public boolean matchesIn(String text) {
        Objects.requireNonNull(text, "text");
        if (pattern.isEmpty()) {
            return true;
        }

        int textIndex = 0;
        int patternIndex = 0;
        while (textIndex < text.length()) {
            if (text.charAt(textIndex) == pattern.charAt(patternIndex)) {
                textIndex++;
                patternIndex++;
                if (patternIndex == pattern.length()) {
                    return true;
                }
            } else if (patternIndex > 0) {
                patternIndex = lps[patternIndex - 1];
            } else {
                textIndex++;
            }
        }
        return false;
    }
}
