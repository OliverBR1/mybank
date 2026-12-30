package com.techoliver.notifications.application.port.in;

import com.techoliver.notifications.domain.TransferCompleted;

public interface NotifyTransferUseCase {

    /**
     * Notifies both people. If it fails, repeating it notifies only who was left out.
     *
     * @return how many e-mails were sent now, which is zero for a repeated event
     */
    int notify(TransferCompleted event);
}
