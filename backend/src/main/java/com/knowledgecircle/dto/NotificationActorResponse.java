package com.knowledgecircle.dto;

/**
 * Current public view of the user who caused a notification.
 * When anonymous is true, the actor is the author of an anonymous question
 * acting on that question: the real id, name and picture are hidden.
 */
public record NotificationActorResponse(
        Long id,
        String username,
        String profilePicture,
        boolean anonymous) {
}
