package br.project.mywallet.domain.model;

import java.math.BigDecimal;

public record FinancialTotals(BigDecimal grossIncome, BigDecimal expenses,
        BigDecimal investments, BigDecimal netIncome) {
    public static FinancialTotals of(BigDecimal income, BigDecimal expenses, BigDecimal investments) {
        return new FinancialTotals(income, expenses, investments, income.subtract(expenses).subtract(investments));
    }

    public static FinancialTotals zero() {
        return of(new BigDecimal("0.00"), new BigDecimal("0.00"), new BigDecimal("0.00"));
    }

    public FinancialTotals add(FinancialTotals other) {
        return of(grossIncome.add(other.grossIncome), expenses.add(other.expenses), investments.add(other.investments));
    }

    public static FinancialTotals forTransaction(Transaction transaction) {
        var zero = new BigDecimal("0.00");
        if (Boolean.TRUE.equals(transaction.getIncome())) return of(transaction.getAmount(), zero, zero);
        if (transaction.getTransactionType() == br.project.mywallet.domain.enums.TransactionType.INVESTMENT) {
            return of(zero, zero, transaction.getAmount());
        }
        return of(zero, transaction.getAmount(), zero);
    }
}
