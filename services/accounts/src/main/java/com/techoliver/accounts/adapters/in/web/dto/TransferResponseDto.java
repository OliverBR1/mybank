package com.techoliver.accounts.adapters.in.web.dto;

import com.techoliver.accounts.application.port.in.TransferUseCase;
import com.techoliver.accounts.domain.MaskedName;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record TransferResponseDto(UUID id, String destinationNumber, String recipientName, BigDecimal amount,
                                  Instant createdAt) {

    public static TransferResponseDto from(TransferUseCase.Receipt receipt) {
        var transfer = receipt.transfer();
        var destination = receipt.destination();
        return new TransferResponseDto(transfer.id(), destination.number().formatted(),
                MaskedName.of(destination.holderName()).value(), transfer.amount(), transfer.createdAt());
    }
}
