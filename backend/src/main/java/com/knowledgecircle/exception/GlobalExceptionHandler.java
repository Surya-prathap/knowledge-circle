package com.knowledgecircle.exception;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

/**
 * Turns exceptions into small JSON error bodies.
 * Internal exception details never reach the client.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** 400: one entry per field that failed validation. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(error -> errors.put(error.getField(), error.getDefaultMessage()));
        return ResponseEntity.badRequest().body(errors);
    }

    /** 409: the email is already registered. */
    @ExceptionHandler(DuplicateEmailException.class)
    public ResponseEntity<Map<String, String>> handleDuplicateEmail(DuplicateEmailException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", ex.getMessage()));
    }

    /** 404: the question id does not exist. */
    @ExceptionHandler(QuestionNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleQuestionNotFound(QuestionNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", ex.getMessage()));
    }

    /** 404: the answer id does not exist. */
    @ExceptionHandler(AnswerNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleAnswerNotFound(AnswerNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", ex.getMessage()));
    }

    /** 403: the user is not the author of the answer. */
    @ExceptionHandler(AnswerForbiddenException.class)
    public ResponseEntity<Map<String, String>> handleAnswerForbidden(AnswerForbiddenException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", ex.getMessage()));
    }

    /** 403: the user is not the author of the question. */
    @ExceptionHandler(QuestionForbiddenException.class)
    public ResponseEntity<Map<String, String>> handleQuestionForbidden(QuestionForbiddenException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", ex.getMessage()));
    }

    /** 404: the comment id does not exist. */
    @ExceptionHandler(CommentNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleCommentNotFound(CommentNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", ex.getMessage()));
    }

    /** 403: the user is not the author of the comment. */
    @ExceptionHandler(CommentForbiddenException.class)
    public ResponseEntity<Map<String, String>> handleCommentForbidden(CommentForbiddenException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", ex.getMessage()));
    }

    /** 400: a reply cannot be added to another reply. */
    @ExceptionHandler(CommentReplyNotAllowedException.class)
    public ResponseEntity<Map<String, String>> handleCommentReplyNotAllowed(CommentReplyNotAllowedException ex) {
        return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
    }

    /** 400: the vote value is not 1 or -1. */
    @ExceptionHandler(InvalidVoteException.class)
    public ResponseEntity<Map<String, String>> handleInvalidVote(InvalidVoteException ex) {
        return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
    }

    /** 403: the user tried to vote on their own content. */
    @ExceptionHandler(VoteForbiddenException.class)
    public ResponseEntity<Map<String, String>> handleVoteForbidden(VoteForbiddenException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", ex.getMessage()));
    }

    /** 401: wrong email or wrong password. */
    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<Map<String, String>> handleInvalidCredentials(InvalidCredentialsException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", ex.getMessage()));
    }

    /** 404: the attachment id does not exist or its file is missing. */
    @ExceptionHandler(AttachmentNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleAttachmentNotFound(AttachmentNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", ex.getMessage()));
    }

    /** 404: the tag id does not exist. */
    @ExceptionHandler(TagNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleTagNotFound(TagNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", ex.getMessage()));
    }

    /** 400: a tag name or tag count breaks the rules. */
    @ExceptionHandler(TagValidationException.class)
    public ResponseEntity<Map<String, String>> handleTagValidation(TagValidationException ex) {
        return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
    }

    /** 404: the notification id does not exist. */
    @ExceptionHandler(NotificationNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleNotificationNotFound(NotificationNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", ex.getMessage()));
    }

    /** 403: the notification belongs to another user. */
    @ExceptionHandler(NotificationForbiddenException.class)
    public ResponseEntity<Map<String, String>> handleNotificationForbidden(NotificationForbiddenException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", ex.getMessage()));
    }

    /** 400: an attachment breaks the file rules. */
    @ExceptionHandler(AttachmentValidationException.class)
    public ResponseEntity<Map<String, String>> handleAttachmentValidation(AttachmentValidationException ex) {
        return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
    }

    /** 400: no file part was sent with the upload request. */
    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<Map<String, String>> handleMissingPart(MissingServletRequestPartException ex) {
        return ResponseEntity.badRequest().body(Map.of("error", "Select at least one file to upload."));
    }

    /** 400: the upload is larger than the hard multipart limit. */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, String>> handleMaxUploadSize(MaxUploadSizeExceededException ex) {
        return ResponseEntity.badRequest().body(Map.of(
                "error", "Images must be 10 MB or smaller and PDFs must be 20 MB or smaller."));
    }
}
