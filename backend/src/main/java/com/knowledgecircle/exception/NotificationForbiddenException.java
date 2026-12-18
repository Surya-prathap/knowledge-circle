package com.knowledgecircle.exception;

/** 403: the notification belongs to another user. */
public class NotificationForbiddenException extends RuntimeException {
    public NotificationForbiddenException() {
        super("You cannot change this notification.");
    }
}
