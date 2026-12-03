package com.lostfound.daa;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class KmpStringMatchingTest {
    @Test
    void buildsLpsForEmptySimpleAndOverlappingPatterns() {
        assertArrayEquals(new int[0], KmpStringMatching.buildLps(""));
        assertArrayEquals(new int[]{0}, KmpStringMatching.buildLps("A"));
        assertArrayEquals(new int[]{0, 0, 0}, KmpStringMatching.buildLps("ABC"));
        assertArrayEquals(new int[]{0, 1, 2, 3}, KmpStringMatching.buildLps("AAAA"));
        assertArrayEquals(new int[]{0, 0, 1, 2, 0}, KmpStringMatching.buildLps("ABABC"));
        assertArrayEquals(new int[]{0, 0, 1, 2, 3, 0, 1}, KmpStringMatching.buildLps("ABABACA"));
    }

    @Test
    void findsLiteralOccurrencesAndHandlesOverlaps() {
        assertMatch(true, "black backpack", "pack");
        assertMatch(true, "black wallet", "wallet");
        assertMatch(true, "black wallet", "black");
        assertMatch(false, "black wallet", "leather");
        assertMatch(true, "black leather wallet", "leather wallet");
        assertMatch(true, "ABABABC", "ABABC");
        assertMatch(true, "AAAAAB", "AAAB");
        assertMatch(true, "AAAAA", "AAA");
        assertMatch(false, "ABC", "ABCD");
        assertMatch(true, "ABC", "ABC");
        assertMatch(true, "ABC", "C");
        assertMatch(false, "ABC", "D");
        assertMatch(true, "tag #42 [café 🔑] desk", "[café 🔑]");
        assertMatch(false, "tag #42 [café 🔑] desk", "[CAFÉ 🔑]");
    }

    @Test
    void handlesEmptyStringsAndRejectsNullLikeStringContains() {
        assertMatch(true, "ABC", "");
        assertMatch(true, "", "");
        assertMatch(false, "", "A");
        assertThrows(NullPointerException.class, () -> new KmpStringMatching(null));
        assertThrows(NullPointerException.class, () -> new KmpStringMatching("").matchesIn(null));
    }

    @Test
    void reusesPreparedPatternAcrossLongRepetitiveTexts() {
        KmpStringMatching pattern = new KmpStringMatching("A".repeat(5000) + "B");
        String text = "A".repeat(100_000);
        assertFalse(pattern.matchesIn(text));
        assertTrue(pattern.matchesIn(text + "B"));
        assertFalse(pattern.matchesIn(text + "C"));
    }

    @Test
    void agreesWithStringContainsForSeededInputs() {
        Random random = new Random(398548L);
        for (int i = 0; i < 10_000; i++) {
            String alphabet = i % 2 == 0 ? "AAAB" : "ab09 !.#é中🔑";
            String text = randomString(random, alphabet, random.nextInt(121));
            String pattern;
            if (i % 3 == 0) {
                int start = random.nextInt(text.length() + 1);
                int end = start + random.nextInt(text.length() - start + 1);
                pattern = text.substring(start, end);
            } else {
                pattern = randomString(random, alphabet, random.nextInt(141));
            }
            assertMatch(text.contains(pattern), text, pattern);
        }
    }

    private static String randomString(Random random, String alphabet, int length) {
        StringBuilder result = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            result.append(alphabet.charAt(random.nextInt(alphabet.length())));
        }
        return result.toString();
    }

    private static void assertMatch(boolean expected, String text, String pattern) {
        assertEquals(expected, new KmpStringMatching(pattern).matchesIn(text),
                () -> "text=[" + text + "], pattern=[" + pattern + "]");
    }
}
