package com.knowledgecircle.exception;

/**
 * Thrown when registration uses an email that is already in the table.
 * The handler turns it into HTTP 409.
 */
public class DuplicateEmailException extends RuntimeException {

    public DuplicateEmailException(String message) {
        super(message);
    }
}
