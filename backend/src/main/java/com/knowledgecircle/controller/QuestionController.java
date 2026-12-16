package com.knowledgecircle.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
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

    /** 200 with all questions, newest first. 401 when not logged in. */
    @GetMapping
    public ResponseEntity<List<QuestionResponse>> list() {
        return ResponseEntity.ok(questionService.findAll());
    }

    /** 200 with one question. 404 when the id does not exist. 401 when not logged in. */
    @GetMapping("/{id}")
    public ResponseEntity<QuestionResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(questionService.findById(id));
    }

    /** 200 with the updated question. 400 for bad input. 403 for another user. 404 when missing. */
    @PutMapping("/{id}")
    public ResponseEntity<QuestionResponse> update(@PathVariable Long id,
                                                   @Valid @RequestBody QuestionRequest request,
                                                   Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        return ResponseEntity.ok(questionService.update(id, request, user));
    }

    /** 204 when deleted. 403 for another user. 404 when missing. */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id, Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        questionService.delete(id, user);
        return ResponseEntity.noContent().build();
    }
}
