package com.techoliver.accounts.adapters.in.web.dto;

import com.techoliver.accounts.application.port.in.FindRecipientUseCase;

public record RecipientResponseDto(String number, String holderName) {

    public static RecipientResponseDto from(FindRecipientUseCase.Recipient recipient) {
        return new RecipientResponseDto(recipient.number().formatted(), recipient.holderName().value());
    }
}
