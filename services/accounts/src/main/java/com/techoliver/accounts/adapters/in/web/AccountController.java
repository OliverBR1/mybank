package com.techoliver.accounts.adapters.in.web;

import com.techoliver.accounts.adapters.in.web.dto.AccountResponseDto;
import com.techoliver.accounts.adapters.in.web.dto.RecipientResponseDto;
import com.techoliver.accounts.adapters.in.web.dto.StatementResponseDto;
import com.techoliver.accounts.adapters.in.web.dto.TransferRequestDto;
import com.techoliver.accounts.adapters.in.web.dto.TransferResponseDto;
import com.techoliver.accounts.application.port.in.FindAccountUseCase;
import com.techoliver.accounts.application.port.in.FindRecipientUseCase;
import com.techoliver.accounts.application.port.in.FindStatementUseCase;
import com.techoliver.accounts.application.port.in.TransferUseCase;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/accounts")
class AccountController {

    private final FindAccountUseCase findAccount;
    private final FindRecipientUseCase findRecipient;
    private final FindStatementUseCase findStatement;
    private final TransferUseCase transfer;

    AccountController(FindAccountUseCase findAccount, FindRecipientUseCase findRecipient,
                      FindStatementUseCase findStatement, TransferUseCase transfer) {
        this.findAccount = findAccount;
        this.findRecipient = findRecipient;
        this.findStatement = findStatement;
        this.transfer = transfer;
    }

    @GetMapping("/me")
    AccountResponseDto currentAccount(@AuthenticationPrincipal Jwt token) {
        return AccountResponseDto.from(findAccount.findByUserId(userId(token)));
    }

    @GetMapping("/recipients/{number}")
    RecipientResponseDto recipient(@PathVariable String number) {
        return RecipientResponseDto.from(findRecipient.findByNumber(number));
    }

    @PostMapping("/me/transfers")
    @ResponseStatus(HttpStatus.CREATED)
    TransferResponseDto transfer(@AuthenticationPrincipal Jwt token,
                                 @RequestHeader("Idempotency-Key") UUID idempotencyKey,
                                 @RequestBody TransferRequestDto request) {
        return TransferResponseDto.from(transfer.transfer(request.toCommand(userId(token), idempotencyKey)));
    }

    @GetMapping("/me/statement")
    StatementResponseDto statement(@AuthenticationPrincipal Jwt token,
                                   @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate from,
                                   @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate to,
                                   @RequestParam(defaultValue = "0") int page,
                                   @RequestParam(defaultValue = "20") int size) {
        var query = new FindStatementUseCase.Query(userId(token), from, to, page, size);
        return StatementResponseDto.from(findStatement.find(query), page, size);
    }

    private static UUID userId(Jwt token) {
        return UUID.fromString(token.getSubject());
    }
}
