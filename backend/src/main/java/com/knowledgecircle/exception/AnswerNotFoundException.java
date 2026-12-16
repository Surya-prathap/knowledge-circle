package com.knowledgecircle.exception;

/**
 * The requested answer id does not exist.
 */
public class AnswerNotFoundException extends RuntimeException {

    public AnswerNotFoundException(Long id) {
        super("Answer not found with id " + id);
    }
}
