package br.project.mywallet.application.dto;

import java.util.List;
import java.util.UUID;

public record AssignCreditCardExpensesRequest(
        List<UUID> transactionUuids,
        List<UUID> recurringTransactionUuids) {
}
