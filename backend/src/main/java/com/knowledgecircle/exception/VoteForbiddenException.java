package com.knowledgecircle.exception;

/**
 * The authenticated user tried to vote on their own question or answer.
 */
public class VoteForbiddenException extends RuntimeException {

    public VoteForbiddenException() {
        super("You cannot vote on your own question or answer");
    }
}
