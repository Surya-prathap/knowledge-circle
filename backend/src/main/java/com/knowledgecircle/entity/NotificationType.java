package com.knowledgecircle.entity;

/**
 * Stable notification event types. These names are sent to clients and
 * must stay unchanged when new clients (for example an Android app) are added.
 */
public enum NotificationType {

    ANSWER_RECEIVED("answered your question"),
    COMMENT_ON_ANSWER("commented on your answer"),
    REPLY_TO_COMMENT("replied to your comment"),
    ANSWER_UPVOTED("upvoted your answer"),
    ANSWER_DOWNVOTED("downvoted your answer"),
    QUESTION_UPVOTED("upvoted your question"),
    QUESTION_DOWNVOTED("downvoted your question"),
    QUESTION_FOLLOWED("started following your question"),
    ANSWER_ON_FOLLOWED_QUESTION("answered a question you're following");

    private final String actionPhrase;

    NotificationType(String actionPhrase) {
        this.actionPhrase = actionPhrase;
    }

    /** Action part of the message, without the actor name. */
    public String actionPhrase() {
        return actionPhrase;
    }
}
