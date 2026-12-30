package com.techoliver.users.config;

import com.techoliver.users.application.port.in.FindUserUseCase;
import com.techoliver.users.application.port.in.RegisterUserUseCase;
import com.techoliver.users.application.port.out.IdentityProvider;
import com.techoliver.users.application.port.out.UserRepository;
import com.techoliver.users.application.service.FindUserService;
import com.techoliver.users.application.service.RegisterUserService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/** Creates the use cases here so that the application layer does not depend on Spring. */
@Configuration
class UseCaseConfig {

    @Bean
    Clock clock() {
        return Clock.system(ZoneId.of("America/Sao_Paulo"));
    }

    @Bean
    RegisterUserUseCase registerUserUseCase(UserRepository users, IdentityProvider identityProvider, Clock clock) {
        return new RegisterUserService(users, identityProvider, clock);
    }

    @Bean
    FindUserUseCase findUserUseCase(UserRepository users) {
        return new FindUserService(users);
    }
}
