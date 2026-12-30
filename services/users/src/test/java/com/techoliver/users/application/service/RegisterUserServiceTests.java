package com.techoliver.users.application.service;

import com.techoliver.users.application.port.in.RegisterUserUseCase.Command;
import com.techoliver.users.application.port.out.IdentityProvider;
import com.techoliver.users.application.port.out.UserRepository;
import com.techoliver.users.domain.InvalidRegistrationException;
import com.techoliver.users.domain.UserAlreadyExistsException;
import com.techoliver.users.domain.UserRegistered;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class RegisterUserServiceTests {

    private static final UUID ID = UUID.randomUUID();
    private static final Command VALID = new Command("Maria Silva", "maria@mybank.test", "52998224725",
            LocalDate.of(1990, 5, 20), "a-good-password");

    private static final Instant NOW = Instant.parse("2026-12-29T12:00:00Z");

    private final UserRepository users = mock();
    private final IdentityProvider identityProvider = mock();
    private final RegisterUserService service = new RegisterUserService(users, identityProvider,
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void savesTheProfileWithTheIdOfTheLoginAndTheEvent() {
        when(identityProvider.createLogin(any())).thenReturn(ID);

        var user = service.register(VALID);

        assertThat(user.id()).isEqualTo(ID);
        var event = ArgumentCaptor.forClass(UserRegistered.class);
        verify(users).save(eq(user), event.capture());
        assertThat(event.getValue().eventId()).isNotNull();
        assertThat(event.getValue()).returns(ID, UserRegistered::userId)
                .returns(NOW, UserRegistered::occurredAt)
                .returns(user.name(), UserRegistered::name)
                .returns(user.email(), UserRegistered::email);
        verify(identityProvider, never()).deleteLogin(any());
    }

    @Test
    void doesNotCreateALoginForInvalidData() {
        var invalid = new Command("Maria", "x", "1", null, "short");

        assertThatExceptionOfType(InvalidRegistrationException.class).isThrownBy(() -> service.register(invalid));
        verifyNoInteractions(users, identityProvider);
    }

    @Test
    void doesNotCreateALoginForSomeoneAlreadyRegistered() {
        when(users.existsByEmailOrDocument(any(), any())).thenReturn(true);

        assertThatExceptionOfType(UserAlreadyExistsException.class).isThrownBy(() -> service.register(VALID));
        verifyNoInteractions(identityProvider);
    }

    @Test
    void removesTheLoginWhenTheProfileCannotBeSaved() {
        when(identityProvider.createLogin(any())).thenReturn(ID);
        doThrow(new IllegalStateException("database is down")).when(users).save(any(), any());

        assertThatExceptionOfType(IllegalStateException.class).isThrownBy(() -> service.register(VALID));
        verify(identityProvider).deleteLogin(ID);
    }

    @Test
    void keepsTheOriginalErrorWhenRemovingTheLoginAlsoFails() {
        when(identityProvider.createLogin(any())).thenReturn(ID);
        doThrow(new IllegalStateException("database is down")).when(users).save(any(), any());
        doThrow(new IllegalStateException("keycloak is down")).when(identityProvider).deleteLogin(ID);

        assertThatExceptionOfType(IllegalStateException.class).isThrownBy(() -> service.register(VALID))
                .withMessage("database is down")
                .satisfies(e -> assertThat(e.getSuppressed()).hasSize(1));
    }
}
