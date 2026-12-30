package com.techoliver.users.adapters.in.web;

import com.techoliver.users.adapters.in.web.dto.UserRequestDto;
import com.techoliver.users.adapters.in.web.dto.UserResponseDto;
import com.techoliver.users.application.port.in.FindUserUseCase;
import com.techoliver.users.application.port.in.RegisterUserUseCase;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/users")
public class UserController {

    private final RegisterUserUseCase registerUser;
    private final FindUserUseCase findUser;

    public UserController(RegisterUserUseCase registerUser, FindUserUseCase findUser) {
        this.registerUser = registerUser;
        this.findUser = findUser;
    }

    @PostMapping
    public ResponseEntity<UserResponseDto> createUser(@RequestBody UserRequestDto request) {
        var user = registerUser.register(request.toCommand());
        return ResponseEntity.created(URI.create("/users/me")).body(UserResponseDto.from(user));
    }

    @GetMapping("/me")
    public UserResponseDto currentUser(@AuthenticationPrincipal Jwt token) {
        return UserResponseDto.from(findUser.findById(UUID.fromString(token.getSubject())));
    }
}
