package com.knowledgecircle.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.knowledgecircle.dto.VoteRequest;
import com.knowledgecircle.dto.VoteResponse;
import com.knowledgecircle.entity.User;
import com.knowledgecircle.service.VoteService;

import jakarta.validation.Valid;

/**
 * Vote endpoints for questions and answers.
 * SecurityConfig asks for a login here, so only a valid JWT gets through.
 */
@RestController
public class VoteController {

    private final VoteService voteService;

    public VoteController(VoteService voteService) {
        this.voteService = voteService;
    }

    /** 200 with new totals. 400 for a bad value. 403 on own question. 404 when missing. */
    @PutMapping("/api/questions/{questionId}/vote")
    public ResponseEntity<VoteResponse> voteOnQuestion(@PathVariable Long questionId,
                                                       @Valid @RequestBody VoteRequest request,
                                                       Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        return ResponseEntity.ok(voteService.voteOnQuestion(questionId, request.value(), user));
    }

    /** 200 with new totals. The vote is removed if it exists. 404 when missing. */
    @DeleteMapping("/api/questions/{questionId}/vote")
    public ResponseEntity<VoteResponse> removeQuestionVote(@PathVariable Long questionId,
                                                           Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        return ResponseEntity.ok(voteService.removeQuestionVote(questionId, user));
    }

    /** 200 with new totals. 400 for a bad value. 403 on own answer. 404 when missing. */
    @PutMapping("/api/answers/{answerId}/vote")
    public ResponseEntity<VoteResponse> voteOnAnswer(@PathVariable Long answerId,
                                                     @Valid @RequestBody VoteRequest request,
                                                     Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        return ResponseEntity.ok(voteService.voteOnAnswer(answerId, request.value(), user));
    }

    /** 200 with new totals. The vote is removed if it exists. 404 when missing. */
    @DeleteMapping("/api/answers/{answerId}/vote")
    public ResponseEntity<VoteResponse> removeAnswerVote(@PathVariable Long answerId,
                                                         Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        return ResponseEntity.ok(voteService.removeAnswerVote(answerId, user));
    }
}
