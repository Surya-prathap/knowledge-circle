package com.knowledgecircle.dto;

import java.time.LocalDateTime;

/**
 * Public view of an answer.
 * The author is shown only as id and name.
 */
public record AnswerResponse(
        Long id,
        String content,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        boolean accepted,
        Long authorId,
        String authorName,
        long upvotes,
        long downvotes,
        int userVote) {
}
