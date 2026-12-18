package com.knowledgecircle.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.knowledgecircle.entity.Question;

/**
 * Checks smart-search ranking and related-question scoring without a database.
 */
class QuestionSearchServiceTest {

    private final QuestionSearchService service = new QuestionSearchService(null);

    private static Question question(long id, String title, String content, int day) {
        Question question = new Question(title, content, null);
        question.setId(id);
        question.setCreatedAt(LocalDateTime.of(2026, 1, day, 10, 0));
        question.setUpdatedAt(question.getCreatedAt());
        return question;
    }

    private static Question question(long id, String title, String content) {
        return question(id, title, content, (int) (id % 28) + 1);
    }

    private static List<Long> ids(List<Question> questions) {
        return questions.stream().map(Question::getId).toList();
    }

    @Test
    void ranksTitleMatchesAboveContentMatches() {
        Question titleMatch = question(1, "Alpha guide", "other words");
        Question contentMatch = question(2, "Other guide", "alpha appears here");

        List<Question> ranked = service.rankSearch(List.of(contentMatch, titleMatch), "alpha", "newest");

        assertEquals(List.of(1L, 2L), ids(ranked));
    }

    @Test
    void givesExtraWeightToExactAndPhraseTitleMatches() {
        Question exact = question(1, "Spring Boot", "unrelated");
        Question phrase = question(2, "Spring Boot guide", "unrelated");
        Question split = question(3, "Spring guide", "boot details");
        Question contentOnly = question(4, "Guide", "spring boot details");

        List<Question> ranked = service.rankSearch(
                List.of(contentOnly, split, phrase, exact), "spring boot", "newest");

        assertEquals(List.of(1L, 2L, 3L, 4L), ids(ranked));
    }

    @Test
    void ignoresCaseSeparatorsAndExtraSpaces() {
        Question match = question(1, "Database Connection Guide", "details");
        Question other = question(2, "Cooking recipes", "pasta");

        List<Question> ranked = service.rankSearch(
                List.of(match, other), "  DATA-BASE   conn ", "newest");

        assertEquals(List.of(1L), ids(ranked));
    }

    @Test
    void supportsPartialKeywordMatching() {
        Question match = question(1, "Troubleshooting connection problems", "details");
        Question other = question(2, "Cooking recipes", "pasta");

        List<Question> ranked = service.rankSearch(List.of(match, other), "conn", "newest");

        assertEquals(List.of(1L), ids(ranked));
    }

    @Test
    void matchesCompactTextWithoutSpaces() {
        Question match = question(1, "Spring Boot basics", "details");
        Question other = question(2, "Cooking recipes", "pasta");

        List<Question> ranked = service.rankSearch(List.of(match, other), "springboot", "newest");

        assertEquals(List.of(1L), ids(ranked));
    }

    @Test
    void requiresEveryKeywordToMatchAcrossTitleAndContent() {
        Question combined = question(1, "Spring title", "docker content");
        Question partial = question(2, "Spring only", "nothing else");

        List<Question> ranked = service.rankSearch(
                List.of(combined, partial), "spring docker", "newest");

        assertEquals(List.of(1L), ids(ranked));
    }

    @Test
    void ignoresStopWordsInSearchKeywords() {
        Question match = question(1, "Fix bug", "details");
        Question other = question(2, "How to cook", "pasta");

        List<Question> ranked = service.rankSearch(List.of(match, other), "how to fix bug", "newest");

        assertEquals(List.of(1L), ids(ranked));
    }

    @Test
    void usesNewestOrOldestAsTieBreaker() {
        Question older = question(1, "Alpha old", "same", 1);
        Question newer = question(2, "Alpha new", "same", 2);

        assertEquals(List.of(2L, 1L),
                ids(service.rankSearch(List.of(older, newer), "alpha", "newest")));
        assertEquals(List.of(1L, 2L),
                ids(service.rankSearch(List.of(older, newer), "alpha", "oldest")));
    }

    @Test
    void keepsDateSortingWhenSearchIsEmpty() {
        Question older = question(1, "First", "one", 1);
        Question newer = question(2, "Second", "two", 2);

        assertEquals(List.of(2L, 1L),
                ids(service.rankSearch(List.of(older, newer), "   ", "newest")));
        assertEquals(List.of(1L, 2L),
                ids(service.rankSearch(List.of(older, newer), null, "oldest")));
    }

    @Test
    void returnsNoResultsWhenKeywordsDoNotMatch() {
        Question first = question(1, "Cooking recipes", "pasta");
        Question second = question(2, "Gardening tips", "soil");

        assertTrue(service.rankSearch(List.of(first, second), "database", "newest").isEmpty());
    }

    @Test
    void ranksRelatedByTitleThenContentAndExcludesUnrelatedAndSelf() {
        Question source = question(10, "Database connection timeout", "pool exhausted");
        Question titleRelated = question(1, "Database connection guide", "other words");
        Question contentRelated = question(2, "Unrelated title", "database connection");
        Question unrelated = question(3, "Cooking recipes", "pasta");

        List<Question> related = service.rankRelated(
                source, List.of(source, unrelated, contentRelated, titleRelated), 5);

        assertEquals(List.of(1L, 2L), ids(related));
        assertFalse(ids(related).contains(10L));
    }

    @Test
    void relatedQuestionsIgnoreStopWords() {
        Question source = question(10, "How to fix alpha", "details");
        Question unrelated = question(1, "How to cook beta", "pasta");

        assertTrue(service.rankRelated(source, List.of(source, unrelated), 5).isEmpty());
    }

    @Test
    void relatedQuestionsReturnTopFiveMostRelevant() {
        Question source = question(100, "alpha", "details", 1);
        List<Question> questions = new ArrayList<>();
        questions.add(source);
        for (int i = 1; i <= 7; i++) {
            questions.add(question(i, "alpha topic" + i, "unrelated", i));
        }

        List<Question> related = service.rankRelated(source, questions, 5);

        assertEquals(5, related.size());
        assertEquals(List.of(7L, 6L, 5L, 4L, 3L), ids(related));
    }

    @Test
    void relatedQuestionsExcludeQuestionsWithOnlyStopWordsInCommon() {
        Question source = question(10, "How to fix alpha", "the details");
        Question candidate = question(1, "How to cook beta", "the pasta");

        assertTrue(service.rankRelated(source, List.of(source, candidate), 5).isEmpty());
    }

    @Test
    void relatedQuestionsAreEmptyForBlankSourceText() {
        Question source = question(10, "---", "");
        Question candidate = question(1, "Database", "connection");

        assertTrue(service.rankRelated(source, List.of(source, candidate), 5).isEmpty());
    }
}
