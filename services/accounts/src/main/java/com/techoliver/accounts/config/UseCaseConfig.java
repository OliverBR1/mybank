package com.techoliver.accounts.config;

import com.techoliver.accounts.application.port.in.FindAccountUseCase;
import com.techoliver.accounts.application.port.in.OpenAccountUseCase;
import com.techoliver.accounts.application.port.out.AccountRepository;
import com.techoliver.accounts.application.service.FindAccountService;
import com.techoliver.accounts.application.service.OpenAccountService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.security.SecureRandom;
import java.time.Clock;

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
}
