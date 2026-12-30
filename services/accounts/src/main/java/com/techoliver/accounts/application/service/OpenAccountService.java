package com.techoliver.accounts.application.service;

import com.techoliver.accounts.application.port.in.OpenAccountUseCase;
import com.techoliver.accounts.application.port.out.AccountRepository;
import com.techoliver.accounts.domain.Account;
import com.techoliver.accounts.domain.AccountNumber;
import com.techoliver.accounts.domain.Entry;

import java.time.Clock;
import java.util.random.RandomGenerator;

public class OpenAccountService implements OpenAccountUseCase {

    private final AccountRepository accounts;
    private final Clock clock;
    private final RandomGenerator random;

    public OpenAccountService(AccountRepository accounts, Clock clock, RandomGenerator random) {
        this.accounts = accounts;
        this.clock = clock;
        this.random = random;
    }

    /** If the number is already taken, saving fails and the repeated message draws another one. */
    @Override
    public boolean open(Command command) {
        var account = Account.open(command.userId(), command.name(), command.email(), AccountNumber.random(random));
        return accounts.create(account, Entry.initialBalance(account, clock.instant()));
    }
}
