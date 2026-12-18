package com.knowledgecircle.dto;

/**
 * Small question summary shown in a notification.
 * Null when the related question no longer exists.
 */
public record NotificationQuestionResponse(
        Long id,
        String title) {
}
