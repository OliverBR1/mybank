package com.techoliver.accounts.adapters.out.persistence;

import com.techoliver.accounts.application.port.out.UnitOfWork;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionOperations;

import java.util.function.Supplier;

@Component
class SpringUnitOfWork implements UnitOfWork {

    private final TransactionOperations transaction;

    SpringUnitOfWork(TransactionOperations transaction) {
        this.transaction = transaction;
    }

    @Override
    public <T> T run(Supplier<T> work) {
        return transaction.execute(status -> work.get());
    }
}
