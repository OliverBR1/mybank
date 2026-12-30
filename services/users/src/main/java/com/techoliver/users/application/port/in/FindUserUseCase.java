package com.techoliver.users.application.port.in;

import com.techoliver.users.domain.User;

import java.util.UUID;

public interface FindUserUseCase {

    User findById(UUID id);
}
