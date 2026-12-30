package com.techoliver.accounts.application.service;

import com.techoliver.accounts.application.port.in.FindRecipientUseCase;
import com.techoliver.accounts.application.port.out.AccountRepository;
import com.techoliver.accounts.domain.AccountNumber;
import com.techoliver.accounts.domain.FieldChecks;
import com.techoliver.accounts.domain.MaskedName;
import com.techoliver.accounts.domain.RecipientNotFoundException;

public class FindRecipientService implements FindRecipientUseCase {

    private final AccountRepository accounts;

    public FindRecipientService(AccountRepository accounts) {
        this.accounts = accounts;
    }

    @Override
    public Recipient findByNumber(String number) {
        var checks = new FieldChecks();
        var accountNumber = checks.check("number", () -> new AccountNumber(number));
        checks.throwIfInvalid();
        return accounts.findByNumber(accountNumber)
                .map(account -> new Recipient(account.number(), MaskedName.of(account.holderName())))
                .orElseThrow(RecipientNotFoundException::new);
    }
}
