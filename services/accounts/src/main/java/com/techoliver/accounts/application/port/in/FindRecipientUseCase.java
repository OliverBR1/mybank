package com.techoliver.accounts.application.port.in;

import com.techoliver.accounts.domain.AccountNumber;
import com.techoliver.accounts.domain.MaskedName;

public interface FindRecipientUseCase {

    /** Shows who will receive the money, so that the sender can confirm it. */
    Recipient findByNumber(String number);

    record Recipient(AccountNumber number, MaskedName holderName) {
    }
}
