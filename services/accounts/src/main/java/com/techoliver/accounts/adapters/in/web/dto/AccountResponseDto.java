package com.techoliver.accounts.adapters.in.web.dto;

import com.techoliver.accounts.domain.Account;

import java.math.BigDecimal;

public record AccountResponseDto(String number, String holderName, BigDecimal balance) {

    public static AccountResponseDto from(Account account) {
        return new AccountResponseDto(account.number().formatted(), account.holderName(), account.balance());
    }
}
