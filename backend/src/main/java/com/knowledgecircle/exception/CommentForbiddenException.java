package com.knowledgecircle.exception;

/**
 * The authenticated user is not the author of this comment.
 */
public class CommentForbiddenException extends RuntimeException {

    public CommentForbiddenException() {
        super("You can only change your own comments");
    }
}
