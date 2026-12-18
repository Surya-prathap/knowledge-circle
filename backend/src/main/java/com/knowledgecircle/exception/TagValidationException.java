package com.knowledgecircle.exception;

/** Raised when a tag name or tag count breaks the rules. Mapped to 400. */
public class TagValidationException extends RuntimeException {

    public TagValidationException(String message) {
        super(message);
    }
}
