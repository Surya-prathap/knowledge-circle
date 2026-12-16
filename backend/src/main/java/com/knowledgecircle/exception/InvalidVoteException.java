package com.knowledgecircle.exception;

/**
 * The vote value is not 1 or -1.
 */
public class InvalidVoteException extends RuntimeException {

    public InvalidVoteException() {
        super("Vote value must be 1 (upvote) or -1 (downvote)");
    }
}
