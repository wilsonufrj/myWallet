package br.project.mywallet.application.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record MonthBalanceDTO(UUID monthUuid, int year, int month, BigDecimal incomeTotal,
        BigDecimal receivedIncomeTotal, BigDecimal debitExpenseTotal, BigDecimal creditExpenseTotal,
        BigDecimal expenseTotal, BigDecimal investmentTotal, BigDecimal availableBalance,
        ForecastDTO nextMonth) {
    public record ForecastDTO(int year, int month, BigDecimal projectedBalance) { }
}
