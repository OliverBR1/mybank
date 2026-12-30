package com.techoliver.users.adapters.in.web.dto;

import com.techoliver.users.domain.User;

import java.time.LocalDate;
import java.util.UUID;

public record UserResponseDto(UUID id,
                              String name,
                              String email,
                              String document,
                              LocalDate birthDate) {

    public static UserResponseDto from(User user) {
        return new UserResponseDto(user.id(), user.name().value(), user.email().value(),
                user.document().value(), user.birthDate());
    }
}
