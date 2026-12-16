package com.knowledgecircle.dto;

/**
 * Response of POST /api/auth/login.
 * The frontend stores accessToken and sends it back in the Authorization header.
 * The password hash is never part of this response.
 */
public record LoginResponse(
        String accessToken,
        Long id,
        String name,
        String email) {
}
