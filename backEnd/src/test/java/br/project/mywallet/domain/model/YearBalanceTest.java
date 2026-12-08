package br.project.mywallet.domain.model;

import br.project.mywallet.domain.enums.*;
import br.project.mywallet.support.TestData;
import java.math.BigDecimal;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class YearBalanceTest {
    private Transaction add(Month month, String amount, boolean income, TransactionType type, Status status) {
        Transaction transaction = TestData.transaction();
        transaction.setMonth(month);
        transaction.setAmount(new BigDecimal(amount));
        transaction.setIncome(income);
        transaction.setTransactionType(type);
        transaction.setStatus(status);
        month.getTransactions().add(transaction);
        return transaction;
    }

    @Test
    void calculate_ShouldReplacePastPlansWithActualAndKeepCurrentAndFuturePlans() {
        var year = new WalletYear(TestData.wallet(), 2026);
        year.fillMonths();
        Month january = year.getMonths().get(0);
        add(january, "1000.00", true, TransactionType.DEBIT, Status.PAID);
        add(january, "500.00", true, TransactionType.DEBIT, Status.UNPAID);
        add(january, "100.00", false, TransactionType.DEBIT, Status.PAID);
        add(january, "80.00", false, TransactionType.DEBIT, Status.UNPAID);
        add(january, "200.00", false, TransactionType.INVESTMENT, Status.PAID);
        Month february = year.getMonths().get(1);
        add(february, "2000.00", true, TransactionType.DEBIT, Status.UNPAID);
        add(february, "400.00", false, TransactionType.INVESTMENT, Status.UNPAID);
        var balance = YearBalance.calculate(year, YearMonth.of(2026, 2));
        assertEquals(12, balance.months().size());
        assertEquals(new BigDecimal("700.00"), balance.completedActual().netIncome());
        assertEquals(new BigDecimal("2300.00"), balance.estimated().netIncome());
        assertEquals(new BigDecimal("2720.00"), balance.planned().netIncome());
        assertEquals(new BigDecimal("0.00"), balance.months().get(1).actual().grossIncome());
        assertTrue(balance.months().get(0).completed());
        assertFalse(balance.months().get(1).completed());
    }

    @Test
    void calculate_ShouldCountEachCreditInstallmentOnceAndExcludeGeneratedInvoicePayment() {
        var year = new WalletYear(TestData.wallet(), 2026);
        year.fillMonths();
        Month january = year.getMonths().get(0);
        add(january, "50.00", false, TransactionType.CREDIT, Status.PAID);
        Transaction payment = org.mockito.Mockito.mock(Transaction.class);
        org.mockito.Mockito.when(payment.isInvoicePayment()).thenReturn(true);
        january.getTransactions().add(payment);
        var balance = YearBalance.calculate(year, YearMonth.of(2027, 1));
        assertEquals(new BigDecimal("50.00"), balance.estimated().expenses());
        assertEquals(new BigDecimal("0.00"), balance.months().get(1).actual().expenses());
        assertEquals(new BigDecimal("-50.00"), balance.completedActual().netIncome());
    }

    @Test
    void calculate_ShouldFillMissingMonthsWithoutCreatingEntities() {
        var year = new WalletYear(TestData.wallet(), 2026);
        var balance = YearBalance.calculate(year, YearMonth.of(2025, 12));
        assertTrue(year.getMonths().isEmpty());
        assertEquals(12, balance.months().size());
        assertTrue(balance.months().stream().allMatch(month -> month.monthUuid() == null && !month.completed()));
        assertEquals(FinancialTotals.zero(), balance.estimated());
    }

    @Test
    void calculate_WhenMonthEndsOrPastPaymentChanges_ShouldRecalculateWithoutFreezingValues() {
        var year = new WalletYear(TestData.wallet(), 2026);
        year.fillMonths();
        var income = add(year.getMonths().get(11), "100.00", true, TransactionType.DEBIT, Status.UNPAID);
        assertEquals(new BigDecimal("100.00"), YearBalance.calculate(year, YearMonth.of(2026, 12)).estimated().grossIncome());
        assertEquals(new BigDecimal("0.00"), YearBalance.calculate(year, YearMonth.of(2027, 1)).estimated().grossIncome());
        income.setStatus(Status.PAID);
        assertEquals(new BigDecimal("100.00"), YearBalance.calculate(year, YearMonth.of(2027, 1)).estimated().grossIncome());
    }

    @Test
    void calculate_ShouldProvideDeterministicCategoriesWithPaidAndPlannedValues() {
        Month month = TestData.month();
        var transaction = add(month, "25.50", false, TransactionType.DEBIT, Status.UNPAID);
        transaction.setRecurringCategory(RecurringCategory.FIXED_EXPENSE);
        add(month, "10.00", false, TransactionType.INVESTMENT, Status.PAID);
        var summary = FinancialSummary.calculate(month, month.period(), YearMonth.of(2026, 12));
        assertEquals(new BigDecimal("25.50"), summary.categories().get("FIXED_EXPENSE").planned().expenses());
        assertEquals(new BigDecimal("0.00"), summary.categories().get("FIXED_EXPENSE").actual().expenses());
        assertEquals(new BigDecimal("10.00"), summary.categories().get("UNCLASSIFIED").actual().investments());
    }
}
