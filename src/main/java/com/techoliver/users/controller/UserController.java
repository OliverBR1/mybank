package com.techoliver.users.controller;

import com.techoliver.users.model.User;
import com.techoliver.users.service.UserService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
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
    public ResponseEntity<User> createUser(UserDto userDto) {
        // Logic to create a user would go here
        return ResponseEntity.created().body("User created successfully");
    }
}
