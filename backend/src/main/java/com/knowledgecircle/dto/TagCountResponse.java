package com.knowledgecircle.dto;

/** A tag together with the number of questions that use it. */
public record TagCountResponse(Long id, String name, long questionCount) {
}
