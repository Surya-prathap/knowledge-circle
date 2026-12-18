package com.knowledgecircle.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Public view of a question.
 * The author is shown only as id and name. For an anonymous question the
 * author id is null and the name is "Anonymous User". ownedByViewer tells the
 * authenticated viewer that they may edit or delete it, without exposing the
 * real author id. Attachments are metadata only.
 */
public record QuestionResponse(
        Long id,
        String title,
        String content,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        Long authorId,
        String authorName,
        boolean anonymous,
        boolean ownedByViewer,
        long upvotes,
        long downvotes,
        int userVote,
        boolean following,
        List<AttachmentResponse> attachments,
        List<TagResponse> tags) {
}
