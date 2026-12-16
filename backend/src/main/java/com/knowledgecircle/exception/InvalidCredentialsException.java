package com.knowledgecircle.exception;

/**
 * Thrown for a wrong email or a wrong password.
 * The same error is used for both, so a stranger cannot learn which emails exist.
 * The handler turns it into HTTP 401.
 */
public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("Invalid email or password");
    }
}
