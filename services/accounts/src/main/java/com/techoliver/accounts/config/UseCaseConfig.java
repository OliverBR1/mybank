package com.techoliver.accounts.config;

import com.techoliver.accounts.application.port.in.FindAccountUseCase;
import com.techoliver.accounts.application.port.in.FindRecipientUseCase;
import com.techoliver.accounts.application.port.in.FindStatementUseCase;
import com.techoliver.accounts.application.port.in.OpenAccountUseCase;
import com.techoliver.accounts.application.port.in.TransferUseCase;
import com.techoliver.accounts.application.port.out.AccountRepository;
import com.techoliver.accounts.application.port.out.StatementRepository;
import com.techoliver.accounts.application.port.out.TransferRepository;
import com.techoliver.accounts.application.port.out.UnitOfWork;
import com.techoliver.accounts.application.service.FindAccountService;
import com.techoliver.accounts.application.service.FindRecipientService;
import com.techoliver.accounts.application.service.FindStatementService;
import com.techoliver.accounts.application.service.OpenAccountService;
import com.techoliver.accounts.application.service.TransferService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.ZoneId;

/** Creates the use cases here so that the application layer does not depend on Spring. */
@Configuration
class UseCaseConfig {

    @Bean
    OpenAccountUseCase openAccountUseCase(AccountRepository accounts) {
        return new OpenAccountService(accounts, Clock.systemUTC(), new SecureRandom());
    }

    @Bean
    FindAccountUseCase findAccountUseCase(AccountRepository accounts) {
        return new FindAccountService(accounts);
    }

    @Bean
    FindRecipientUseCase findRecipientUseCase(AccountRepository accounts) {
        return new FindRecipientService(accounts);
    }

    @Bean
    FindStatementUseCase findStatementUseCase(AccountRepository accounts, StatementRepository statements) {
        return new FindStatementService(accounts, statements, ZoneId.of("America/Sao_Paulo"));
    }

    @Bean
    TransferUseCase transferUseCase(AccountRepository accounts, TransferRepository transfers, UnitOfWork unitOfWork) {
        return new TransferService(accounts, transfers, unitOfWork, Clock.systemUTC());
    }
}
