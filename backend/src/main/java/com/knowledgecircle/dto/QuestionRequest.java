package com.knowledgecircle.dto;

import java.util.List;

import jakarta.validation.constraints.NotBlank;

/**
 * Body of POST /api/questions and PUT /api/questions/{id}.
 * Only title, content and optional tag names are accepted. The author comes from the JWT.
 */
public record QuestionRequest(

        @NotBlank(message = "Title is required")
        String title,

        @NotBlank(message = "Content is required")
        String content,

        List<String> tags) {
}
