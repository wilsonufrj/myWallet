package br.project.mywallet.domain.model;

import br.project.mywallet.domain.enums.Status;
import br.project.mywallet.domain.enums.TransactionType;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

public record MonthBalance(UUID monthUuid, int year, int month, BigDecimal incomeTotal,
        BigDecimal receivedIncomeTotal, BigDecimal debitExpenseTotal, BigDecimal creditExpenseTotal,
        BigDecimal expenseTotal, BigDecimal investmentTotal, BigDecimal availableBalance,
        Forecast nextMonth) {

    public record Forecast(int year, int month, BigDecimal projectedBalance) { }

    public static MonthBalance calculate(Month previous, Month current, Month following) {
        YearMonth period = current.period();
        YearMonth nextPeriod = period.plusMonths(1);
        Totals prior = totals(previous);
        Totals totals = totals(current);
        Totals next = totals(following);
        BigDecimal debit = totals.debit.add(prior.credit);
        return new MonthBalance(current.getUuid(), period.getYear(), period.getMonthValue(), totals.income,
                totals.receivedIncome, debit, totals.credit, debit.add(totals.credit).add(totals.investment),
                totals.investment, totals.income.subtract(debit).subtract(totals.investment),
                new Forecast(nextPeriod.getYear(), nextPeriod.getMonthValue(),
                        next.income.subtract(next.debit).subtract(next.investment).subtract(totals.credit)));
    }

    private static Totals totals(Month month) {
        Totals totals = new Totals();
        for (Transaction transaction : month == null ? List.<Transaction>of() : month.getTransactions()) {
            // Credit is reserved in the following month, independently of invoice settlement.
            if (transaction.isInvoicePayment()) continue;
            BigDecimal amount = transaction.getAmount();
            boolean paid = transaction.getStatus() == Status.PAID;
            if (Boolean.TRUE.equals(transaction.getIncome())) {
                totals.income = totals.income.add(amount);
                if (paid) totals.receivedIncome = totals.receivedIncome.add(amount);
            } else if (paid) {
                if (transaction.getTransactionType() == TransactionType.INVESTMENT) {
                    totals.investment = totals.investment.add(amount);
                } else if (transaction.getTransactionType() == TransactionType.CREDIT) {
                    totals.credit = totals.credit.add(amount);
                } else {
                    totals.debit = totals.debit.add(amount);
                }
            }
        }
        return totals;
    }

    private static final class Totals {
        private BigDecimal income = new BigDecimal("0.00");
        private BigDecimal receivedIncome = new BigDecimal("0.00");
        private BigDecimal debit = new BigDecimal("0.00");
        private BigDecimal credit = new BigDecimal("0.00");
        private BigDecimal investment = new BigDecimal("0.00");
    }
}
