package com.knowledgecircle.exception;

/**
 * The requested comment id does not exist.
 */
public class CommentNotFoundException extends RuntimeException {

    public CommentNotFoundException(Long id) {
        super("Comment not found with id " + id);
    }
}
