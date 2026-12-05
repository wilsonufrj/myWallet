package br.project.mywallet.domain.model;

import br.project.mywallet.domain.enums.Bank;
import br.project.mywallet.domain.enums.Status;
import br.project.mywallet.domain.enums.TransactionType;
import br.project.mywallet.support.TestData;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MonthBalanceTest {
    @Test
    void calculate_ShouldSumDebitCreditAndInvestmentAndSubtractOnlyDebitFromIncome() {
        var month = TestData.month();
        transaction(month, "5000.00", true, TransactionType.DEBIT, Status.PAID);
        var salary = transaction(month, "1000.00", true, TransactionType.DEBIT, Status.UNPAID);
        var debit = transaction(month, "350.00", false, TransactionType.DEBIT, Status.UNPAID);
        var investment = transaction(month, "600.00", false, TransactionType.INVESTMENT, Status.UNPAID);
        var credit = transaction(month, "100.00", false, TransactionType.CREDIT, Status.PAID);

        var result = MonthBalance.calculate(null, month, null);
        assertEquals(money("6000.00"), result.incomeTotal());
        assertEquals(money("5000.00"), result.receivedIncomeTotal());
        assertEquals(money("350.00"), result.debitExpenseTotal());
        assertEquals(money("100.00"), result.creditExpenseTotal());
        assertEquals(money("1050.00"), result.expenseTotal());
        assertEquals(money("600.00"), result.investmentTotal());
        assertEquals(money("5650.00"), result.availableBalance());
        assertEquals(money("-100.00"), result.nextMonth().projectedBalance());

        debit.setStatus(Status.PAID);
        investment.setStatus(Status.PAID);
        credit.setStatus(Status.UNPAID);
        salary.setStatus(Status.PAID);
        var paid = MonthBalance.calculate(null, month, null);
        assertEquals(money("6000.00"), paid.receivedIncomeTotal());
        assertEquals(result.availableBalance(), paid.availableBalance());
        assertEquals(result.expenseTotal(), paid.expenseTotal());
    }

    @Test
    void calculate_WhenCreditIsLinkedToInvoice_ShouldCountPurchaseNowAndDebitExactlyNextMonth() {
        var december = TestData.month();
        var january = following(december);
        var february = following(january);
        transaction(december, "5000.00", true, TransactionType.DEBIT, Status.UNPAID);
        transaction(january, "4000.00", true, TransactionType.DEBIT, Status.UNPAID);
        transaction(january, "50.00", false, TransactionType.DEBIT, Status.UNPAID);
        var invoice = purchaseWithInvoice(december, "700.00", february.period());
        var payment = transaction(february, "700.00", false, TransactionType.DEBIT, Status.UNPAID);
        invoice.attachPayment(payment);
        invoice.close(invoice.getClosingDate().plusDays(1));

        var current = MonthBalance.calculate(null, december, january);
        assertEquals(money("700.00"), current.creditExpenseTotal());
        assertEquals(money("700.00"), current.expenseTotal());
        assertEquals(money("5000.00"), current.availableBalance());
        assertEquals(2027, current.nextMonth().year());
        assertEquals(1, current.nextMonth().month());
        assertEquals(money("3250.00"), current.nextMonth().projectedBalance());

        var next = MonthBalance.calculate(december, january, february);
        assertEquals(money("750.00"), next.debitExpenseTotal());
        assertEquals(money("0.00"), next.creditExpenseTotal());
        assertEquals(current.nextMonth().projectedBalance(), next.availableBalance());
        assertEquals(money("0.00"), MonthBalance.calculate(january, february, null).availableBalance());
        invoice.changePaymentStatus(Status.PAID);
        assertEquals(next, MonthBalance.calculate(december, january, february));
        assertEquals(money("0.00"), MonthBalance.calculate(january, february, null).expenseTotal());
        invoice.changePaymentStatus(Status.UNPAID);
        assertEquals(next, MonthBalance.calculate(december, january, february));
    }

    @Test
    void calculate_WhenCreditHasNoCard_ShouldReserveItOnceInFollowingMonth() {
        var december = TestData.month();
        var january = following(december);
        transaction(december, "125.10", false, TransactionType.CREDIT, Status.PAID);
        transaction(january, "1000.00", true, TransactionType.DEBIT, Status.PAID);
        assertEquals(money("874.90"), MonthBalance.calculate(december, january, null).availableBalance());
        assertEquals(money("874.90"), MonthBalance.calculate(null, december, january).nextMonth().projectedBalance());
    }

    @Test
    void calculate_WhenInstallmentsSpanMonths_ShouldUseEachInstallmentAndShiftItsDebitOneMonth() {
        var december = TestData.month();
        var january = following(december);
        var february = following(january);
        for (Month month : new Month[]{december, january, february}) {
            var installment = transaction(month, month == december ? "33.34" : "33.33",
                    false, TransactionType.CREDIT, Status.PAID);
            installment.setInstallments(3);
        }
        var result = MonthBalance.calculate(null, december, january);
        assertEquals(money("33.34"), result.creditExpenseTotal());
        assertEquals(money("0.00"), result.availableBalance());
        assertEquals(money("-33.34"), result.nextMonth().projectedBalance());
        assertEquals(money("-33.34"), MonthBalance.calculate(december, january, february).availableBalance());
        assertEquals(money("-33.33"), MonthBalance.calculate(january, february, null).availableBalance());
    }

    @Test
    void calculate_WhenNextMonthHasInvestmentsAndNewCredit_ShouldOnlySubtractItsDebitAndCurrentCredit() {
        var month = TestData.month();
        transaction(month, "9000.00", true, TransactionType.DEBIT, Status.PAID);
        transaction(month, "80.00", false, TransactionType.CREDIT, Status.PAID);
        var next = following(month);
        transaction(next, "1000.10", true, TransactionType.DEBIT, Status.UNPAID);
        transaction(next, "300.00", false, TransactionType.DEBIT, Status.UNPAID);
        transaction(next, "100.10", false, TransactionType.INVESTMENT, Status.PAID);
        transaction(next, "50.00", false, TransactionType.CREDIT, Status.PAID);
        assertEquals(money("620.10"), MonthBalance.calculate(null, month, next).nextMonth().projectedBalance());
        assertEquals(money("620.10"), MonthBalance.calculate(month, next, null).availableBalance());
    }

    @Test
    void calculate_WhenMonthIsEmpty_ShouldReturnZeroTotals() {
        var result = MonthBalance.calculate(null, TestData.month(), null);
        assertEquals(money("0.00"), result.availableBalance());
        assertEquals(money("0.00"), result.expenseTotal());
        assertEquals(money("0.00"), result.nextMonth().projectedBalance());
    }

    private Month following(Month month) {
        var period = month.period().plusMonths(1);
        return new Month(period.getMonth().name(), period.getYear(), month.getWallet(), new ArrayList<>());
    }

    private Transaction transaction(Month month, String amount, boolean income, TransactionType type, Status status) {
        var transaction = TestData.transaction();
        transaction.setMonth(month);
        transaction.setDate(month.period().atDay(4));
        transaction.setAmount(money(amount));
        transaction.setIncome(income);
        transaction.setTransactionType(type);
        transaction.setStatus(status);
        month.getTransactions().add(transaction);
        return transaction;
    }

    private CreditCardInvoice purchaseWithInvoice(Month purchaseMonth, String amount, YearMonth paymentMonth) {
        var card = new CreditCard();
        card.setName("Personal");
        card.setWallet(purchaseMonth.getWallet());
        card.setBank(Bank.NUBANK);
        card.setPaymentDay(10);
        var purchase = transaction(purchaseMonth, amount, false, TransactionType.CREDIT, Status.PAID);
        purchase.setCreditCard(card);
        var invoice = new CreditCardInvoice(card, card.invoice(paymentMonth, java.util.List.of()));
        purchase.setCreditCardInvoice(invoice);
        return invoice;
    }

    private BigDecimal money(String amount) { return new BigDecimal(amount); }
}
