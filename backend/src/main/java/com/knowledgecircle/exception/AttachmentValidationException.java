package com.knowledgecircle.exception;

/**
 * An uploaded file or attachment request breaks the attachment rules.
 */
public class AttachmentValidationException extends RuntimeException {

    public AttachmentValidationException(String message) {
        super(message);
    }
}
