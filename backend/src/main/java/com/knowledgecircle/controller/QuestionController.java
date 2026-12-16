package com.knowledgecircle.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.knowledgecircle.dto.QuestionRequest;
import com.knowledgecircle.dto.QuestionResponse;
import com.knowledgecircle.entity.User;
import com.knowledgecircle.service.QuestionService;

import jakarta.validation.Valid;

/**
 * Question endpoints.
 * SecurityConfig asks for a login here, so only a valid JWT gets through.
 */
@RestController
@RequestMapping("/api/questions")
public class QuestionController {

    private final QuestionService questionService;

    public QuestionController(QuestionService questionService) {
        this.questionService = questionService;
    }

    /** 201 when the question is created. 400 for bad input. 401 when not logged in. */
    @PostMapping
    public ResponseEntity<QuestionResponse> create(@Valid @RequestBody QuestionRequest request,
                                                   Authentication authentication) {
        User author = (User) authentication.getPrincipal();
        QuestionResponse question = questionService.create(request, author);
        return ResponseEntity.status(HttpStatus.CREATED).body(question);
    }
}
