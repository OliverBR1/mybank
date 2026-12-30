package com.techoliver.accounts.adapters.in.web.dto;

import com.techoliver.accounts.application.port.in.TransferUseCase;

import java.math.BigDecimal;
import java.util.UUID;

public record TransferRequestDto(String destinationNumber, BigDecimal amount) {

    public TransferUseCase.Command toCommand(UUID userId, UUID idempotencyKey) {
        return new TransferUseCase.Command(userId, idempotencyKey, destinationNumber, amount);
    }
}
