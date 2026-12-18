package com.knowledgecircle.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Public view of a question.
 * The author is shown only as id and name. Attachments are metadata only.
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
        boolean following,
        List<AttachmentResponse> attachments,
        List<TagResponse> tags) {
}
