package com.knowledgecircle.exception;

/**
 * The authenticated user is not the author of this question.
 */
public class QuestionForbiddenException extends RuntimeException {

    public QuestionForbiddenException() {
        super("You can only change your own questions");
    }
}
