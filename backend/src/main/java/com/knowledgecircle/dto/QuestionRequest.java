package com.knowledgecircle.dto;

import java.util.List;

import jakarta.validation.constraints.NotBlank;

/**
 * Body of POST /api/questions and PUT /api/questions/{id}.
 * Only title, content, optional tag names and the anonymous flag are accepted.
 * The author comes from the JWT. Omitted anonymous means a normal question on
 * create and keeps the current value on update.
 */
public record QuestionRequest(

        @NotBlank(message = "Title is required")
        String title,

        @NotBlank(message = "Content is required")
        String content,

        List<String> tags,

        Boolean anonymous) {
}
