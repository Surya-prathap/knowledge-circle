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

import com.knowledgecircle.dto.CommentRequest;
import com.knowledgecircle.dto.CommentResponse;
import com.knowledgecircle.entity.User;
import com.knowledgecircle.service.CommentService;

import jakarta.validation.Valid;

/**
 * Comment and reply endpoints.
 * SecurityConfig asks for a login here, so only a valid JWT gets through.
 */
@RestController
public class CommentController {

    private final CommentService commentService;

    public CommentController(CommentService commentService) {
        this.commentService = commentService;
    }

    /** 201 when the comment or reply is created. 400 for bad input. 404 when the question or parent is missing. */
    @PostMapping("/api/questions/{questionId}/comments")
    public ResponseEntity<CommentResponse> create(@PathVariable Long questionId,
                                                  @Valid @RequestBody CommentRequest request,
                                                  Authentication authentication) {
        User author = (User) authentication.getPrincipal();
        CommentResponse comment = commentService.create(questionId, request, author);
        return ResponseEntity.status(HttpStatus.CREATED).body(comment);
    }

    /** 200 with the comments and replies of a question, oldest first. 404 when the question is missing. */
    @GetMapping("/api/questions/{questionId}/comments")
    public ResponseEntity<List<CommentResponse>> list(@PathVariable Long questionId) {
        return ResponseEntity.ok(commentService.findByQuestion(questionId));
    }

    /** 200 with the updated comment or reply. 400 for bad input. 403 for another user. 404 when missing. */
    @PutMapping("/api/comments/{commentId}")
    public ResponseEntity<CommentResponse> update(@PathVariable Long commentId,
                                                  @Valid @RequestBody CommentRequest request,
                                                  Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        return ResponseEntity.ok(commentService.update(commentId, request, user));
    }

    /** 204 when deleted. 403 for another user. 404 when missing. */
    @DeleteMapping("/api/comments/{commentId}")
    public ResponseEntity<Void> delete(@PathVariable Long commentId, Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        commentService.delete(commentId, user);
        return ResponseEntity.noContent().build();
    }
}
