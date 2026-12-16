package com.knowledgecircle.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Body of POST /api/questions.
 * Only title and content are accepted. The author comes from the JWT.
 */
public record QuestionRequest(

        @NotBlank(message = "Title is required")
        String title,

        @NotBlank(message = "Content is required")
        String content) {
}
