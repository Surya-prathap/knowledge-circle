package com.knowledgecircle.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Body of POST /api/questions/{questionId}/comments and PUT /api/comments/{commentId}.
 * parentId is optional and only used when a comment is created.
 * The author comes from the JWT.
 */
public record CommentRequest(

        @NotBlank(message = "Content is required")
        String content,

        Long parentId) {
}
