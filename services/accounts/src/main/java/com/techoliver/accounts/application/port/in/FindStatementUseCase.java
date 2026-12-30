package com.techoliver.accounts.application.port.in;

import com.techoliver.accounts.domain.Statement;

import java.time.LocalDate;
import java.util.UUID;

public interface FindStatementUseCase {

    Statement find(Query query);

    /**
     * @param from first day, or null for no limit
     * @param to   last day, or null for no limit
     * @param page starts at zero
     */
    record Query(UUID userId, LocalDate from, LocalDate to, int page, int size) {
    }
}
