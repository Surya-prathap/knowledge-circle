package com.knowledgecircle.dto;

/**
 * Current public view of the user who caused a notification.
 */
public record NotificationActorResponse(
        Long id,
        String username,
        String profilePicture) {
}
