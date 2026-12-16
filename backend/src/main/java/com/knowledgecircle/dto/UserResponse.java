package com.knowledgecircle.dto;

import java.time.LocalDateTime;

/**
 * Public view of a user.
 * The password hash and the plain password never appear here.
 */
public record UserResponse(
        Long id,
        String name,
        String email,
        LocalDateTime createdAt) {
}
