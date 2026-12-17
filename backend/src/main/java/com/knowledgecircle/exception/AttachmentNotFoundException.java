package com.knowledgecircle.exception;

/**
 * The attachment id does not exist, belongs to another question, or its file is missing.
 */
public class AttachmentNotFoundException extends RuntimeException {

    public AttachmentNotFoundException(Long id) {
        super("Attachment not found with id " + id);
    }
}
