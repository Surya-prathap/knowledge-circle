package com.knowledgecircle.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.knowledgecircle.dto.TagCountResponse;
import com.knowledgecircle.entity.Tag;
import com.knowledgecircle.exception.TagNotFoundException;
import com.knowledgecircle.exception.TagValidationException;
import com.knowledgecircle.repository.TagRepository;

/**
 * Tag normalization, lookup, reuse and listing.
 * Names are trimmed, inner spaces are collapsed, and the lowercase form is the
 * unique key, so "Java", "java" and " JAVA " are one tag.
 */
@Service
public class TagService {

    public static final int MAX_TAGS_PER_QUESTION = 5;
    public static final int MAX_TAG_NAME_LENGTH = 30;
    public static final int DEFAULT_POPULAR_LIMIT = 10;
    public static final int MAX_POPULAR_LIMIT = 50;

    private static final Pattern ALLOWED_NAME = Pattern.compile("^[\\p{L}\\p{N}.+#][\\p{L}\\p{N} .+#&_/-]*$");

    private final TagRepository tagRepository;
    private final TagCreationService tagCreationService;

    public TagService(TagRepository tagRepository, TagCreationService tagCreationService) {
        this.tagRepository = tagRepository;
        this.tagCreationService = tagCreationService;
    }

    /** Trims the name and turns repeated inner spaces into one space. */
    public static String normalizeName(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.trim().replaceAll("\\s+", " ");
    }

    /** Unique lowercase lookup key of a tag name. */
    public static String keyOf(String name) {
        return normalizeName(name).toLowerCase(Locale.ROOT);
    }

    /** Parses a comma-separated tags query parameter into unique lowercase keys. */
    public static List<String> filterKeys(String rawParam) {
        if (rawParam == null || rawParam.isBlank()) {
            return List.of();
        }
        Set<String> keys = new LinkedHashSet<>();
        for (String part : rawParam.split(",")) {
            String key = keyOf(part);
            if (!key.isEmpty()) {
                keys.add(key);
            }
        }
        return new ArrayList<>(keys);
    }

    /**
     * Validates tag names, removes case-insensitive duplicates and returns the
     * matching Tag rows, creating missing tags. Order follows the request.
     */
    @Transactional
    public List<Tag> resolveTags(List<String> rawNames) {
        if (rawNames == null || rawNames.isEmpty()) {
            return new ArrayList<>();
        }

        Map<String, String> namesByKey = new LinkedHashMap<>();
        for (String raw : rawNames) {
            String display = normalizeName(raw);
            validateName(display);
            String key = keyOf(display);
            namesByKey.putIfAbsent(key, display);
        }

        if (namesByKey.size() > MAX_TAGS_PER_QUESTION) {
            throw new TagValidationException(
                    "A question can have at most " + MAX_TAGS_PER_QUESTION + " tags.");
        }

        List<Tag> tags = new ArrayList<>(namesByKey.size());
        for (Map.Entry<String, String> entry : namesByKey.entrySet()) {
            tags.add(findOrCreate(entry.getValue(), entry.getKey()));
        }
        return tags;
    }

    private Tag findOrCreate(String displayName, String key) {
        return tagRepository.findByNormalizedName(key)
                .orElseGet(() -> {
                    try {
                        return tagCreationService.findOrCreate(displayName, key);
                    } catch (DataIntegrityViolationException ex) {
                        // Another request created the same tag first. Read it in a fresh transaction.
                        return tagCreationService.findOrCreate(displayName, key);
                    }
                });
    }

    private static void validateName(String display) {
        if (display.isEmpty()) {
            throw new TagValidationException("Tag name is required.");
        }
        if (display.length() > MAX_TAG_NAME_LENGTH) {
            throw new TagValidationException(
                    "Each tag can be at most " + MAX_TAG_NAME_LENGTH + " characters.");
        }
        if (!ALLOWED_NAME.matcher(display).matches()) {
            throw new TagValidationException(
                    "Tags can use letters, numbers, spaces and . + # & _ / - only.");
        }
    }

    @Transactional(readOnly = true)
    public Tag requireTag(Long id) {
        return tagRepository.findById(id)
                .orElseThrow(() -> new TagNotFoundException(id));
    }

    @Transactional(readOnly = true)
    public List<TagCountResponse> listAll() {
        return toResponses(tagRepository.findAllWithQuestionCount());
    }

    @Transactional(readOnly = true)
    public List<TagCountResponse> search(String query) {
        String key = keyOf(query);
        if (key.isEmpty()) {
            return listAll();
        }
        return toResponses(tagRepository.searchWithQuestionCount(key));
    }

    @Transactional(readOnly = true)
    public List<TagCountResponse> popular(int limit) {
        int safeLimit = limit < 1 ? 1 : Math.min(limit, MAX_POPULAR_LIMIT);
        return toResponses(tagRepository.findPopular(PageRequest.of(0, safeLimit)));
    }

    private static List<TagCountResponse> toResponses(List<TagRepository.TagCount> rows) {
        List<TagCountResponse> responses = new ArrayList<>(rows.size());
        for (TagRepository.TagCount row : rows) {
            long count = row.getQuestionCount() == null ? 0L : row.getQuestionCount();
            responses.add(new TagCountResponse(row.getId(), row.getName(), count));
        }
        return responses;
    }
}
