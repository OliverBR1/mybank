package com.techoliver.accounts.application.port.out;

import com.techoliver.accounts.domain.Account;
import com.techoliver.accounts.domain.AccountNumber;
import com.techoliver.accounts.domain.Entry;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface AccountRepository {

    /**
     * Saves the account and its first entry together.
     *
     * @return false, without saving anything, if the user already has an account
     */
    boolean create(Account account, Entry firstEntry);

    Optional<Account> findByUserId(UUID userId);

    Optional<Account> findByNumber(AccountNumber number);

    /**
     * Reads the accounts and keeps anyone else from changing them until the current unit of work ends.
     *
     * @return the accounts by id
     */
    Map<UUID, Account> lock(Set<UUID> ids);
}
