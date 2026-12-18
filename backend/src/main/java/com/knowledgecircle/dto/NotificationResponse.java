package com.knowledgecircle.dto;

import java.time.LocalDateTime;

/**
 * One notification returned to the authenticated recipient.
 * The actor name is read fresh from the user table. The message holds only
 * the action phrase so the frontend can combine it with the actor's name.
 */
public record NotificationResponse(
        Long id,
        String type,
        NotificationActorResponse actor,
        String message,
        NotificationQuestionResponse question,
        Long answerId,
        Long commentId,
        boolean isRead,
        LocalDateTime createdAt) {
}
