package com.knowledgecircle.controller;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.knowledgecircle.dto.UserResponse;
import com.knowledgecircle.entity.User;

/**
 * Profile endpoints.
 * SecurityConfig asks for a login here, so only a valid JWT gets through.
 */
@RestController
@RequestMapping("/api/users")
public class UserController {

    /**
     * Returns the user of the token in the Authorization header.
     * The filter put this user in the SecurityContext already, so no database call is needed.
     */
    @GetMapping("/me")
    public UserResponse me(Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        return new UserResponse(user.getId(), user.getName(), user.getEmail(), user.getCreatedAt());
    }
}
