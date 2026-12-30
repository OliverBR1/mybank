package com.techoliver.notifications.application.port.out;

import com.techoliver.notifications.domain.Notification;

public interface EmailSender {

    void send(Notification notification);
}
