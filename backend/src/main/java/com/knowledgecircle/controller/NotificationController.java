package com.knowledgecircle.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.knowledgecircle.dto.MarkAllReadResponse;
import com.knowledgecircle.dto.NotificationPageResponse;
import com.knowledgecircle.dto.NotificationResponse;
import com.knowledgecircle.dto.UnreadCountResponse;
import com.knowledgecircle.entity.User;
import com.knowledgecircle.service.NotificationService;

/**
 * Notification endpoints for the authenticated user.
 * SecurityConfig asks for a login here, so only a valid JWT gets through.
 * The recipient is always taken from the token, never from the request.
 */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    /** 200 with one page of notifications, newest first. filter is all, unread or read. */
    @GetMapping
    public ResponseEntity<NotificationPageResponse> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String filter,
            Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        return ResponseEntity.ok(notificationService.list(user, filter, page, size));
    }

    /** 200 with the unread notification count of the authenticated user. */
    @GetMapping("/unread-count")
    public ResponseEntity<UnreadCountResponse> unreadCount(Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        return ResponseEntity.ok(new UnreadCountResponse(notificationService.unreadCount(user)));
    }

    /** 200 with the marked notification. 403 for another user. 404 when missing. */
    @PatchMapping("/{id}/read")
    public ResponseEntity<NotificationResponse> markRead(@PathVariable Long id,
                                                         Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        return ResponseEntity.ok(notificationService.markRead(id, user));
    }

    /** 200 with the number of notifications marked as read. */
    @PatchMapping("/read-all")
    public ResponseEntity<MarkAllReadResponse> markAllRead(Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        return ResponseEntity.ok(new MarkAllReadResponse(notificationService.markAllRead(user)));
    }

    /** 204 when deleted. 403 for another user. 404 when missing. */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id, Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        notificationService.delete(id, user);
        return ResponseEntity.noContent().build();
    }
}
