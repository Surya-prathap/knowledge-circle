package com.knowledgecircle.exception;

/**
 * The authenticated user is not the author of this answer.
 */
public class AnswerForbiddenException extends RuntimeException {

    public AnswerForbiddenException() {
        super("You can only change your own answers");
    }
}
