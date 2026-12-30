package com.techoliver.accounts.application.port.in;

import com.techoliver.accounts.domain.Account;

import java.util.UUID;

public interface FindAccountUseCase {

    Account findByUserId(UUID userId);
}
