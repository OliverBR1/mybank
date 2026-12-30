package com.techoliver.notifications.application.port.out;

/** Remembers what was already sent, because the same event may arrive more than once. */
public interface SentNotifications {

    boolean contains(String notificationId);

    void add(String notificationId);
}
