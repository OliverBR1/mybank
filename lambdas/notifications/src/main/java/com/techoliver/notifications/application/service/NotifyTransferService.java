package com.techoliver.notifications.application.service;

import com.techoliver.notifications.application.port.in.NotifyTransferUseCase;
import com.techoliver.notifications.application.port.out.EmailSender;
import com.techoliver.notifications.application.port.out.SentNotifications;
import com.techoliver.notifications.domain.Notification;
import com.techoliver.notifications.domain.TransferCompleted;

public class NotifyTransferService implements NotifyTransferUseCase {

    private final EmailSender emails;
    private final SentNotifications sent;

    public NotifyTransferService(EmailSender emails, SentNotifications sent) {
        this.emails = emails;
        this.sent = sent;
    }

    /** A failure with one person does not keep the other from being notified. */
    @Override
    public int notify(TransferCompleted event) {
        var count = 0;
        RuntimeException failure = null;
        for (var notification : Notification.of(event)) {
            try {
                if (sendOnce(notification)) {
                    count++;
                }
            } catch (RuntimeException e) {
                if (failure == null) {
                    failure = e;
                } else {
                    failure.addSuppressed(e);
                }
            }
        }
        if (failure != null) {
            throw failure;
        }
        return count;
    }

    /**
     * Recorded only after sending: if the Lambda stops in between, the person gets a second e-mail, which is
     * better than none.
     */
    private boolean sendOnce(Notification notification) {
        if (sent.contains(notification.id())) {
            return false;
        }
        emails.send(notification);
        sent.add(notification.id());
        return true;
    }
}
