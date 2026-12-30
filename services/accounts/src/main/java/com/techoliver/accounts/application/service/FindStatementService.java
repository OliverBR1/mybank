package com.techoliver.accounts.application.service;

import com.techoliver.accounts.application.port.in.FindStatementUseCase;
import com.techoliver.accounts.application.port.out.AccountRepository;
import com.techoliver.accounts.application.port.out.StatementRepository;
import com.techoliver.accounts.domain.AccountNotFoundException;
import com.techoliver.accounts.domain.FieldChecks;
import com.techoliver.accounts.domain.Statement;
import com.techoliver.accounts.domain.StatementPeriod;

import java.time.ZoneId;

public class FindStatementService implements FindStatementUseCase {

    private static final int MAX_SIZE = 100;

    private final AccountRepository accounts;
    private final StatementRepository statements;
    private final ZoneId zone;

    /** @param zone decides when each day starts and ends */
    public FindStatementService(AccountRepository accounts, StatementRepository statements, ZoneId zone) {
        this.accounts = accounts;
        this.statements = statements;
        this.zone = zone;
    }

    @Override
    public Statement find(Query query) {
        var checks = new FieldChecks();
        var period = checks.check("from", () -> StatementPeriod.of(query.from(), query.to(), zone));
        checks.check("page", () -> require(query.page() >= 0, "A página começa em 0."));
        checks.check("size", () -> require(query.size() >= 1 && query.size() <= MAX_SIZE,
                "Peça de 1 a " + MAX_SIZE + " lançamentos por página."));
        checks.throwIfInvalid();

        var account = accounts.findByUserId(query.userId())
                .orElseThrow(() -> new AccountNotFoundException(query.userId()));
        return statements.find(account.id(), period, query.page(), query.size());
    }

    private static boolean require(boolean valid, String message) {
        if (!valid) {
            throw new IllegalArgumentException(message);
        }
        return true;
    }
}
