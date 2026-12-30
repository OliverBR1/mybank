package com.techoliver.accounts.application.service;

import com.techoliver.accounts.application.port.in.FindAccountUseCase;
import com.techoliver.accounts.application.port.out.AccountRepository;
import com.techoliver.accounts.domain.Account;
import com.techoliver.accounts.domain.AccountNotFoundException;

import java.util.UUID;

public class FindAccountService implements FindAccountUseCase {

    private final AccountRepository accounts;

    public FindAccountService(AccountRepository accounts) {
        this.accounts = accounts;
    }

    @Override
    public Account findByUserId(UUID userId) {
        return accounts.findByUserId(userId).orElseThrow(() -> new AccountNotFoundException(userId));
    }
}
