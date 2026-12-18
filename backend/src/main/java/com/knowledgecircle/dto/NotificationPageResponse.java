package com.knowledgecircle.dto;

import java.util.List;

/**
 * One page of notifications, newest first.
 */
public record NotificationPageResponse(
        List<NotificationResponse> items,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean hasMore) {
}
