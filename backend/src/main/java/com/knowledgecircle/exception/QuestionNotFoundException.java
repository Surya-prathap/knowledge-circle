package com.knowledgecircle.exception;

/**
 * The requested question id does not exist.
 */
public class QuestionNotFoundException extends RuntimeException {

    public QuestionNotFoundException(Long id) {
        super("Question not found with id " + id);
    }
}
