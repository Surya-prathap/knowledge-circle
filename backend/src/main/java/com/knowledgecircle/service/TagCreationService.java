package com.knowledgecircle.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.knowledgecircle.entity.Tag;
import com.knowledgecircle.repository.TagRepository;

/**
 * Runs tag creation in its own transaction.
 * If two requests create the same tag together, the database unique key stops
 * the second insert and the caller can retry and read the existing row.
 */
@Service
public class TagCreationService {

    private final TagRepository tagRepository;

    public TagCreationService(TagRepository tagRepository) {
        this.tagRepository = tagRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Tag findOrCreate(String displayName, String normalizedName) {
        return tagRepository.findByNormalizedName(normalizedName)
                .orElseGet(() -> tagRepository.saveAndFlush(new Tag(displayName, normalizedName)));
    }
}
