package com.knowledgecircle.service;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.knowledgecircle.dto.LoginRequest;
import com.knowledgecircle.dto.LoginResponse;
import com.knowledgecircle.dto.RegisterRequest;
import com.knowledgecircle.dto.UserResponse;
import com.knowledgecircle.entity.User;
import com.knowledgecircle.exception.DuplicateEmailException;
import com.knowledgecircle.exception.InvalidCredentialsException;
import com.knowledgecircle.repository.UserRepository;
import com.knowledgecircle.security.JwtService;

/**
 * Registration and login logic.
 * Passwords are hashed with BCrypt. A token is made only after the password matches.
 */
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    public UserResponse register(RegisterRequest request) {
        // Emails are compared in lowercase, so "Ann@Mail.com" and "ann@mail.com" are one account.
        String email = request.email().trim().toLowerCase();

        if (userRepository.existsByEmail(email)) {
            throw new DuplicateEmailException("Email is already registered");
        }

        User user = new User(
                request.name().trim(),
                email,
                passwordEncoder.encode(request.password()));

        User saved = userRepository.save(user);

        return new UserResponse(saved.getId(), saved.getName(), saved.getEmail(), saved.getCreatedAt());
    }

    public LoginResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase();

        // Wrong email and wrong password give the same 401, so the answer reveals nothing.
        User user = userRepository.findByEmail(email)
                .filter(found -> passwordEncoder.matches(request.password(), found.getPasswordHash()))
                .orElseThrow(InvalidCredentialsException::new);

        String token = jwtService.generateToken(user.getEmail());

        return new LoginResponse(token, user.getId(), user.getName(), user.getEmail());
    }
}
