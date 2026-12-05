package br.project.mywallet.application.dto;

import java.util.List;
import java.util.UUID;

public record CloneTransactionsRequest(List<UUID> transactionUuids, UUID targetMonthUuid, UUID targetCreditCardUuid) {
    public CloneTransactionsRequest(List<UUID> transactionUuids, UUID targetMonthUuid) {
        this(transactionUuids, targetMonthUuid, null);
    }
}
