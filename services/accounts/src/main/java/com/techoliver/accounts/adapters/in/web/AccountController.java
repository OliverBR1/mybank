package com.techoliver.accounts.adapters.in.web;

import com.techoliver.accounts.adapters.in.web.dto.AccountResponseDto;
import com.techoliver.accounts.application.port.in.FindAccountUseCase;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/accounts")
class AccountController {

    private final FindAccountUseCase findAccount;

    AccountController(FindAccountUseCase findAccount) {
        this.findAccount = findAccount;
    }

    @GetMapping("/me")
    AccountResponseDto currentAccount(@AuthenticationPrincipal Jwt token) {
        return AccountResponseDto.from(findAccount.findByUserId(UUID.fromString(token.getSubject())));
    }
}
