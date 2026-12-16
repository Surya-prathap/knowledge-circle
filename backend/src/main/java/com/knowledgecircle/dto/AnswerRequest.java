package com.knowledgecircle.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Body of POST /api/questions/{questionId}/answers and PUT /api/answers/{answerId}.
 * Only content is accepted. The author comes from the JWT.
 */
public record AnswerRequest(

        @NotBlank(message = "Content is required")
        String content) {
}
