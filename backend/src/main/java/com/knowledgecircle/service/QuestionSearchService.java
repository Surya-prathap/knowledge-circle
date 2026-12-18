package com.knowledgecircle.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.knowledgecircle.entity.Question;
import com.knowledgecircle.exception.QuestionNotFoundException;
import com.knowledgecircle.repository.QuestionRepository;

/**
 * Smart search and related-question logic for questions.
 * Matching and scoring happen in memory, so no extra table or search engine is needed.
 */
@Service
public class QuestionSearchService {

    public static final int DEFAULT_RELATED_LIMIT = 5;
    public static final int MAX_RELATED_LIMIT = 20;
    public static final int DEFAULT_SEARCH_LIMIT = 20;
    public static final int MAX_SEARCH_LIMIT = 50;
    public static final int SEARCH_RELATED_LIMIT = 3;

    static final int TITLE_KEYWORD_SCORE = 10;
    static final int CONTENT_KEYWORD_SCORE = 4;
    static final int TITLE_PHRASE_BONUS = 15;
    static final int EXACT_TITLE_BONUS = 10;

    static final int RELATED_SOURCE_TITLE_TO_TITLE = 6;
    static final int RELATED_SOURCE_TITLE_TO_CONTENT = 3;
    static final int RELATED_SOURCE_CONTENT_TO_TITLE = 3;
    static final int RELATED_SOURCE_CONTENT_TO_CONTENT = 1;

    private final QuestionRepository questionRepository;

    public QuestionSearchService(QuestionRepository questionRepository) {
        this.questionRepository = questionRepository;
    }

    /** Ranked search over all questions. Empty search keeps date ordering. */
    @Transactional(readOnly = true)
    public List<Question> search(String search, String sort) {
        return rankSearch(questionRepository.findAllWithAuthor(), search, sort);
    }

    /** Related questions for one question, or 404 when the question does not exist. */
    @Transactional(readOnly = true)
    public List<Question> findRelated(Long questionId, int limit) {
        List<Question> all = questionRepository.findAllWithAuthor();
        Question source = all.stream()
                .filter(question -> Objects.equals(question.getId(), questionId))
                .findFirst()
                .orElseThrow(() -> new QuestionNotFoundException(questionId));
        return rankRelated(source, all, limit);
    }

    /** Search results, each with a small list of related questions. */
    @Transactional(readOnly = true)
    public List<SearchHit> searchWithRelated(String search, Integer limit, String sort) {
        List<Question> all = questionRepository.findAllWithAuthor();
        List<Question> results = rankSearch(all, search, sort);
        int resultLimit = clampSearchLimit(limit);
        if (results.size() > resultLimit) {
            results = results.subList(0, resultLimit);
        }

        List<SearchHit> hits = new ArrayList<>(results.size());
        for (Question question : results) {
            hits.add(new SearchHit(question, rankRelated(question, all, SEARCH_RELATED_LIMIT)));
        }
        return hits;
    }

    /** Scores and orders questions for a search query. Visible for unit tests. */
    List<Question> rankSearch(List<Question> questions, String search, String sort) {
        boolean oldestFirst = "oldest".equalsIgnoreCase(sort);
        Comparator<Question> dateOrder = dateOrder(oldestFirst);

        String normalizedQuery = SearchText.normalize(search);
        List<String> keywords = SearchText.distinctKeywords(search);
        if (normalizedQuery.isEmpty() || keywords.isEmpty()) {
            return questions.stream().sorted(dateOrder).toList();
        }

        return questions.stream()
                .map(question -> new Scored(question, searchScore(question, normalizedQuery, keywords)))
                .filter(scored -> scored.score() > 0)
                .sorted(Comparator.comparingInt(Scored::score).reversed()
                        .thenComparing(Scored::question, dateOrder))
                .map(Scored::question)
                .toList();
    }

    /** Scores and orders related questions. Visible for unit tests. */
    List<Question> rankRelated(Question source, List<Question> questions, int limit) {
        int relatedLimit = clampRelatedLimit(limit);
        List<String> sourceTitle = SearchText.distinctKeywords(source.getTitle());
        List<String> sourceContent = SearchText.distinctKeywords(source.getContent());
        if (sourceTitle.isEmpty() && sourceContent.isEmpty()) {
            return List.of();
        }

        return questions.stream()
                .filter(candidate -> candidate != source && !Objects.equals(candidate.getId(), source.getId()))
                .map(candidate -> new Scored(candidate, relatedScore(sourceTitle, sourceContent, candidate)))
                .filter(scored -> scored.score() > 0)
                .sorted(Comparator.comparingInt(Scored::score).reversed()
                        .thenComparing(Scored::question, dateOrder(false)))
                .limit(relatedLimit)
                .map(Scored::question)
                .toList();
    }

    private int searchScore(Question question, String normalizedQuery, List<String> keywords) {
        String normalizedTitle = SearchText.normalize(question.getTitle());
        String normalizedContent = SearchText.normalize(question.getContent());
        List<String> titleTokens = split(normalizedTitle);
        List<String> contentTokens = split(normalizedContent);
        String compactTitle = normalizedTitle.replace(" ", "");
        String compactContent = normalizedContent.replace(" ", "");
        String compactQuery = normalizedQuery.replace(" ", "");

        int score = 0;
        for (String keyword : keywords) {
            boolean inTitle = SearchText.matches(keyword, titleTokens, compactTitle);
            boolean inContent = SearchText.matches(keyword, contentTokens, compactContent);
            if (inTitle) {
                score += TITLE_KEYWORD_SCORE;
            } else if (inContent) {
                score += CONTENT_KEYWORD_SCORE;
            } else {
                // Every keyword must match in the title or the content.
                return 0;
            }
        }

        if (normalizedTitle.equals(normalizedQuery)
                || (!compactQuery.isEmpty() && compactTitle.equals(compactQuery))) {
            score += EXACT_TITLE_BONUS;
        }
        if (normalizedTitle.contains(normalizedQuery)
                || (!compactQuery.isEmpty() && compactTitle.contains(compactQuery))) {
            score += TITLE_PHRASE_BONUS;
        }
        return score;
    }

    private int relatedScore(List<String> sourceTitle,
                             List<String> sourceContent,
                             Question candidate) {
        Set<String> candidateTitle = new HashSet<>(SearchText.keywords(candidate.getTitle()));
        Set<String> candidateContent = new HashSet<>(SearchText.keywords(candidate.getContent()));

        int score = 0;
        for (String keyword : sourceTitle) {
            if (candidateTitle.contains(keyword)) {
                score += RELATED_SOURCE_TITLE_TO_TITLE;
            } else if (candidateContent.contains(keyword)) {
                score += RELATED_SOURCE_TITLE_TO_CONTENT;
            }
        }
        for (String keyword : sourceContent) {
            if (candidateTitle.contains(keyword)) {
                score += RELATED_SOURCE_CONTENT_TO_TITLE;
            } else if (candidateContent.contains(keyword)) {
                score += RELATED_SOURCE_CONTENT_TO_CONTENT;
            }
        }
        return score;
    }

    private static List<String> split(String normalized) {
        if (normalized.isEmpty()) {
            return List.of();
        }
        return List.of(normalized.split(" "));
    }

    private static Comparator<Question> dateOrder(boolean oldestFirst) {
        Comparator<Question> byDate = Comparator.comparing(
                Question::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder()));
        Comparator<Question> byId = Comparator.comparing(
                Question::getId, Comparator.nullsLast(Comparator.naturalOrder()));
        if (oldestFirst) {
            return byDate.thenComparing(byId);
        }
        return byDate.reversed().thenComparing(byId.reversed());
    }

    private static int clampRelatedLimit(int limit) {
        if (limit < 1) {
            return 1;
        }
        return Math.min(limit, MAX_RELATED_LIMIT);
    }

    private static int clampSearchLimit(Integer limit) {
        if (limit == null) {
            return DEFAULT_SEARCH_LIMIT;
        }
        if (limit < 1) {
            return 1;
        }
        return Math.min(limit, MAX_SEARCH_LIMIT);
    }

    private record Scored(Question question, int score) {
    }

    /** One search result together with its related questions. */
    public record SearchHit(Question question, List<Question> related) {
    }
}
