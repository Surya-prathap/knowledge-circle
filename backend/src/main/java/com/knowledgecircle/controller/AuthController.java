package com.knowledgecircle.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.knowledgecircle.dto.LoginRequest;
import com.knowledgecircle.dto.LoginResponse;
import com.knowledgecircle.dto.RegisterRequest;
import com.knowledgecircle.dto.UserResponse;
import com.knowledgecircle.service.AuthService;

import jakarta.validation.Valid;

/**
 * Authentication endpoints. Both are open in SecurityConfig.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /** 201 when the user is created. 400 for bad input. 409 for a used email. */
    @PostMapping("/register")
    public ResponseEntity<UserResponse> register(@Valid @RequestBody RegisterRequest request) {
        UserResponse user = authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(user);
    }

    /** 200 with the token. 400 for bad input. 401 for a wrong email or password. */
    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }
}
