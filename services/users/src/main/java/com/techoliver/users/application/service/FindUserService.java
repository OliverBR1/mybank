package com.techoliver.users.application.service;

import com.techoliver.users.application.port.in.FindUserUseCase;
import com.techoliver.users.application.port.out.UserRepository;
import com.techoliver.users.domain.User;
import com.techoliver.users.domain.UserNotFoundException;

import java.util.UUID;

public class FindUserService implements FindUserUseCase {

    private final UserRepository users;

    public FindUserService(UserRepository users) {
        this.users = users;
    }

    @Override
    public User findById(UUID id) {
        return users.findById(id).orElseThrow(() -> new UserNotFoundException(id));
    }
}
