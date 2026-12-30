package com.techoliver.accounts.application.port.out;

import com.techoliver.accounts.domain.Statement;
import com.techoliver.accounts.domain.StatementPeriod;

import java.util.UUID;

public interface StatementRepository {

    Statement find(UUID accountId, StatementPeriod period, int page, int size);
}
