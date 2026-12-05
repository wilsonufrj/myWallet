package br.project.mywallet.application.dto;

import java.util.List;
import java.util.UUID;

public record CloneRecurringTransactionsRequest(List<UUID> recurringTransactionUuids, UUID targetWalletUuid, UUID targetCreditCardUuid) {
    public CloneRecurringTransactionsRequest(List<UUID> recurringTransactionUuids, UUID targetWalletUuid) {
        this(recurringTransactionUuids, targetWalletUuid, null);
    }
}
