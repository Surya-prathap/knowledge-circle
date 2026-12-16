package com.knowledgecircle.dto;

import java.time.LocalDateTime;

/**
 * Public view of a comment or reply.
 * parentId is null for a top-level comment.
 */
public record CommentResponse(
        Long id,
        String content,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        Long parentId,
        Long authorId,
        String authorName) {
}
