package com.knowledgecircle.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Checks text normalization, keyword extraction and matching rules.
 * No database or Spring context is needed.
 */
class SearchTextTest {

    @Test
    void normalizesCaseSeparatorsAndExtraSpaces() {
        assertEquals("hello world spring boot guide",
                SearchText.normalize("  Hello,   WORLD!!  spring-boot_guide "));
        assertEquals("", SearchText.normalize(null));
        assertEquals("", SearchText.normalize("   ---   "));
    }

    @Test
    void compactRemovesSpacesAndSeparators() {
        assertEquals("databaseconnection", SearchText.compact("Data-Base  Connection"));
        assertEquals("springboot", SearchText.compact("Spring Boot"));
    }

    @Test
    void extractsMeaningfulKeywordsAndDropsStopWords() {
        assertEquals(List.of("fix", "database", "connection"),
                SearchText.keywords("How to fix the database connection?"));
    }

    @Test
    void fallsBackToAllWordsWhenEveryWordIsAStopWord() {
        assertEquals(List.of("how", "to"), SearchText.keywords("how to"));
    }

    @Test
    void distinctKeywordsKeepsOrderAndRemovesDuplicates() {
        assertEquals(List.of("spring", "boot"), SearchText.distinctKeywords("Spring boot spring"));
    }

    @Test
    void matchesPartialWordsAndCompactText() {
        List<String> tokens = SearchText.tokens("Spring Boot");

        assertTrue(SearchText.matches("conn", SearchText.tokens("database connection"), "databaseconnection"));
        assertTrue(SearchText.matches("springboot", tokens, SearchText.compact("Spring Boot")));
        assertTrue(SearchText.matches("boot", tokens, SearchText.compact("Spring Boot")));
        assertFalse(SearchText.matches("docker", tokens, SearchText.compact("Spring Boot")));
        assertFalse(SearchText.matches("", tokens, SearchText.compact("Spring Boot")));
    }
}
