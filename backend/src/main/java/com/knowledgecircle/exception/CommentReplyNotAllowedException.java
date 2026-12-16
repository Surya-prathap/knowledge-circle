package com.knowledgecircle.exception;

/**
 * A reply cannot be added to another reply. Replies have one level only.
 */
public class CommentReplyNotAllowedException extends RuntimeException {

    public CommentReplyNotAllowedException() {
        super("You can only reply to a comment, not to a reply");
    }
}
