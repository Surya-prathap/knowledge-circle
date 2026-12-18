package com.knowledgecircle.exception;

/** Raised when a tag id does not exist. Mapped to 404. */
public class TagNotFoundException extends RuntimeException {

    public TagNotFoundException(Long id) {
        super("Tag not found: " + id);
    }
}
