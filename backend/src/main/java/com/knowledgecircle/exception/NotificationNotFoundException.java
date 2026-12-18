package com.knowledgecircle.exception;

/** 404: the notification id does not exist. */
public class NotificationNotFoundException extends RuntimeException {
    public NotificationNotFoundException(Long id) {
        super("Notification not found: " + id);
    }
}
