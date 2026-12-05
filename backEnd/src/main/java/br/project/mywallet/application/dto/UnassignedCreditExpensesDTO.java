package br.project.mywallet.application.dto;

import java.util.List;

public record UnassignedCreditExpensesDTO(
        List<TransactionDTO> transactions,
        List<RecurringTransactionDTO> recurringTransactions) {
}
