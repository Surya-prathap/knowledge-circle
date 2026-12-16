package com.knowledgecircle.dto;

import java.time.LocalDateTime;

/**
 * Public view of a question.
 * The author is shown only as id and name.
 */
public record QuestionResponse(
        Long id,
        String title,
        String content,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        Long authorId,
        String authorName,
        long upvotes,
        long downvotes,
        int userVote,
        boolean following) {
}
