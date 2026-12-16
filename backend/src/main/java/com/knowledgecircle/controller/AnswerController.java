package com.knowledgecircle.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.knowledgecircle.dto.AnswerRequest;
import com.knowledgecircle.dto.AnswerResponse;
import com.knowledgecircle.entity.User;
import com.knowledgecircle.service.AnswerService;

import jakarta.validation.Valid;

/**
 * Answer endpoints.
 * SecurityConfig asks for a login here, so only a valid JWT gets through.
 */
@RestController
public class AnswerController {

    private final AnswerService answerService;

    public AnswerController(AnswerService answerService) {
        this.answerService = answerService;
    }

    /** 201 when the answer is created. 400 for bad input. 404 when the question is missing. */
    @PostMapping("/api/questions/{questionId}/answers")
    public ResponseEntity<AnswerResponse> create(@PathVariable Long questionId,
                                                 @Valid @RequestBody AnswerRequest request,
                                                 Authentication authentication) {
        User author = (User) authentication.getPrincipal();
        AnswerResponse answer = answerService.create(questionId, request, author);
        return ResponseEntity.status(HttpStatus.CREATED).body(answer);
    }

    /** 200 with the answers of a question, oldest first. 404 when the question is missing. */
    @GetMapping("/api/questions/{questionId}/answers")
    public ResponseEntity<List<AnswerResponse>> list(@PathVariable Long questionId,
                                                     Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        return ResponseEntity.ok(answerService.findByQuestion(questionId, user));
    }

    /** 200 with the updated answer. 400 for bad input. 403 for another user. 404 when missing. */
    @PutMapping("/api/answers/{answerId}")
    public ResponseEntity<AnswerResponse> update(@PathVariable Long answerId,
                                                 @Valid @RequestBody AnswerRequest request,
                                                 Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        return ResponseEntity.ok(answerService.update(answerId, request, user));
    }

    /** 200 with the accepted answer. 403 for another user. 404 when missing or not part of the question. */
    @PutMapping("/api/questions/{questionId}/answers/{answerId}/accept")
    public ResponseEntity<AnswerResponse> accept(@PathVariable Long questionId,
                                                 @PathVariable Long answerId,
                                                 Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        return ResponseEntity.ok(answerService.accept(questionId, answerId, user));
    }

    /** 200 with the answer. 403 for another user. 404 when missing or not part of the question. */
    @PutMapping("/api/questions/{questionId}/answers/{answerId}/unaccept")
    public ResponseEntity<AnswerResponse> unaccept(@PathVariable Long questionId,
                                                   @PathVariable Long answerId,
                                                   Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        return ResponseEntity.ok(answerService.unaccept(questionId, answerId, user));
    }

    /** 204 when deleted. 403 for another user. 404 when missing. */
    @DeleteMapping("/api/answers/{answerId}")
    public ResponseEntity<Void> delete(@PathVariable Long answerId, Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        answerService.delete(answerId, user);
        return ResponseEntity.noContent().build();
    }
}
