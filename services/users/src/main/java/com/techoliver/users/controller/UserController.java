package com.techoliver.users.controller;

import com.techoliver.users.controller.dto.UserRequestDto;
import com.techoliver.users.controller.dto.UserResponseDto;
import com.techoliver.users.service.UserService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @PostMapping
    public ResponseEntity<UserResponseDto> createUser(@RequestBody UserRequestDto request) {
        // Registration is not implemented yet, so do not pretend a user was created.
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }
}
