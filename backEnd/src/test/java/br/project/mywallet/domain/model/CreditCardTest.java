package br.project.mywallet.domain.model;

import br.project.mywallet.domain.enums.*;
import br.project.mywallet.support.TestData;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

class CreditCardTest {
    private CreditCard card() {
        CreditCard card = new CreditCard();
        card.setName("Personal card");
        card.setBank(Bank.NUBANK);
        card.setPaymentDay(31);
        card.setCreditLimit(new BigDecimal("1000.00"));
        card.setWallet(TestData.wallet());
        return card;
    }

    private Transaction purchase(CreditCard card, LocalDate date, String amount) {
        var transaction = TestData.transaction();
        transaction.getMonth().setWallet(card.getWallet());
        transaction.setDate(date);
        transaction.setAmount(new BigDecimal(amount));
        transaction.setPaymentMethod(PaymentMethod.CARD);
        transaction.setTransactionType(TransactionType.CREDIT);
        transaction.setCreditCard(card);
        return transaction;
    }

    @Test
    void paymentDate_ShouldClampDueDayInShortMonthsIncludingLeapYears() {
        var card = card();
        card.validate();
        assertEquals(LocalDate.of(2027, 1, 31), card.paymentDate(YearMonth.of(2027, 1)));
        assertEquals(LocalDate.of(2027, 2, 28), card.paymentDate(YearMonth.of(2027, 2)));
        assertEquals(LocalDate.of(2028, 2, 29), card.paymentDate(YearMonth.of(2028, 2)));
        assertEquals(LocalDate.of(2027, 4, 30), card.paymentDate(YearMonth.of(2027, 4)));
    }

    @Test
    void invoice_ShouldIncludePurchasesAfterPreviousClosingThroughCurrentClosingForThisCard() {
        var card = card();
        card.setPaymentDay(10);
        var previousClosing = purchase(card, LocalDate.of(2026, 12, 3), "100.00");
        var first = purchase(card, LocalDate.of(2026, 12, 4), "10.10");
        var last = purchase(card, LocalDate.of(2027, 1, 3), "20.20");
        var nextCycle = purchase(card, LocalDate.of(2027, 1, 4), "500.00");
        var otherCard = purchase(card(), LocalDate.of(2026, 12, 5), "100.00");
        var invoice = card.invoice(YearMonth.of(2027, 1), List.of(previousClosing, first, last, nextCycle, otherCard));
        assertEquals(List.of(first, last), invoice.transactions());
        assertEquals(new BigDecimal("30.30"), invoice.getTotal());
        assertEquals(card.getUuid(), invoice.creditCardUuid());
        assertEquals("Personal card", invoice.cardName());
        assertEquals(LocalDate.of(2026, 12, 4), invoice.periodStart());
        assertEquals(LocalDate.of(2027, 1, 3), invoice.closingDate());
        assertEquals(LocalDate.of(2027, 1, 10), invoice.paymentDate());
        assertEquals(new BigDecimal("0.00"), card.invoice(YearMonth.of(2026, 12), List.of(first)).getTotal());
    }

    @Test
    void closingDate_ShouldSubtractSevenCalendarDaysAcrossMonthsYearsAndLeapYears() {
        var card = card();
        assertEquals(7, card.getClosingDaysBeforePayment());
        assertEquals(LocalDate.of(2027, 2, 21), card.closingDate(YearMonth.of(2027, 2)));
        assertEquals(LocalDate.of(2028, 2, 22), card.closingDate(YearMonth.of(2028, 2)));
        card.setPaymentDay(3);
        assertEquals(LocalDate.of(2026, 12, 27), card.closingDate(YearMonth.of(2027, 1)));
        assertEquals(LocalDate.of(2027, 2, 24), card.closingDate(YearMonth.of(2027, 3)));
        assertEquals(LocalDate.of(2028, 2, 25), card.closingDate(YearMonth.of(2028, 3)));
    }

    @Test
    void paymentDateForPurchase_ShouldIncludeClosingDayAndDeferFollowingDay() {
        var card = card();
        card.setPaymentDay(10);
        assertEquals(LocalDate.of(2027, 1, 10), card.paymentDateForPurchase(LocalDate.of(2027, 1, 3)));
        assertEquals(LocalDate.of(2027, 2, 10), card.paymentDateForPurchase(LocalDate.of(2027, 1, 4)));
        assertEquals(LocalDate.of(2027, 1, 10), card.paymentDateForPurchase(LocalDate.of(2026, 12, 31)));
        card.setPaymentDay(5);
        assertEquals(LocalDate.of(2027, 2, 5), card.paymentDateForPurchase(LocalDate.of(2027, 1, 29)));
        assertEquals(LocalDate.of(2027, 3, 5), card.paymentDateForPurchase(LocalDate.of(2027, 1, 30)));
        assertThrows(IllegalArgumentException.class,
                () -> card.paymentDateForPurchase(LocalDate.of(9999, 12, 31)));
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 5, 7, 10, 28, 29, 30, 31})
    void invoices_ShouldIncludeEveryPurchaseExactlyOnceAcrossShortMonths(int paymentDay) {
        var card = card();
        card.setPaymentDay(paymentDay);
        for (var date = LocalDate.of(2027, 12, 1); date.isBefore(LocalDate.of(2028, 4, 1)); date = date.plusDays(1)) {
            var purchase = purchase(card, date, "1.00");
            int occurrences = 0;
            for (var month = YearMonth.of(2027, 12); month.isBefore(YearMonth.of(2028, 6)); month = month.plusMonths(1)) {
                var invoice = card.invoice(month, List.of(purchase));
                if (!invoice.transactions().isEmpty()) {
                    occurrences++;
                    assertEquals(card.paymentDateForPurchase(date), invoice.paymentDate());
                    assertFalse(date.isAfter(invoice.closingDate()));
                    assertEquals(invoice.paymentDate().minusDays(7), invoice.closingDate());
                }
            }
            assertEquals(1, occurrences, date.toString());
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, 32})
    void validate_WhenPaymentDayIsInvalid_ShouldReject(int day) {
        var card = card();
        card.setPaymentDay(day);
        assertThrows(IllegalArgumentException.class, card::validate);
    }

    @Test
    void validate_WhenRequiredDataIsMissing_ShouldReject() {
        var card = card();
        card.setName(" ");
        assertThrows(IllegalArgumentException.class, card::validate);
        card.setName("x".repeat(256));
        assertThrows(IllegalArgumentException.class, card::validate);
        card.setName("Card");
        card.setBank(null);
        assertThrows(IllegalArgumentException.class, card::validate);
        card.setBank(Bank.NUBANK);
        card.setWallet(null);
        assertThrows(IllegalArgumentException.class, card::validate);
        card.setWallet(TestData.wallet());
        card.setPaymentDay(null);
        assertThrows(IllegalArgumentException.class, card::validate);
    }

    @Test
    void validate_WhenPurchaseIsNotCreditExpenseOrHasInconsistentParentBankOrDate_ShouldReject() {
        var card = card();
        var transaction = purchase(card, LocalDate.of(2026, 12, 3), "10.00");
        transaction.validate();
        transaction.setIncome(true);
        assertThrows(IllegalArgumentException.class, transaction::validate);
        transaction.setIncome(false);
        transaction.setTransactionType(TransactionType.DEBIT);
        assertThrows(IllegalArgumentException.class, transaction::validate);
        transaction.setTransactionType(TransactionType.CREDIT);
        transaction.setPaymentMethod(PaymentMethod.PIX);
        assertThrows(IllegalArgumentException.class, transaction::validate);
        transaction.setPaymentMethod(PaymentMethod.CARD);
        transaction.setBank(Bank.ITAU);
        assertThrows(IllegalArgumentException.class, transaction::validate);
        transaction.setBank(Bank.NUBANK);
        transaction.setDate(LocalDate.of(2027, 1, 1));
        assertThrows(IllegalArgumentException.class, transaction::validate);
        transaction.setDate(LocalDate.of(2026, 12, 3));
        transaction.getMonth().setWallet(TestData.wallet());
        assertThrows(IllegalArgumentException.class, transaction::validate);
    }

    @Test
    void revise_ShouldMoveCardAssociationWithoutChangingIdentity() {
        var first = card();
        var second = card();
        second.setWallet(first.getWallet());
        var original = purchase(first, LocalDate.of(2026, 12, 3), "10.00");
        var uuid = original.getUuid();
        original.attachToCreditCard();
        var revision = purchase(second, LocalDate.of(2026, 12, 3), "15.00");
        original.revise(revision);
        assertEquals(uuid, original.getUuid());
        assertTrue(first.getTransactions().isEmpty());
        assertEquals(List.of(original), second.getTransactions());
        assertEquals(new BigDecimal("15.00"), original.getAmount());
    }

    @Test
    void setWallet_ShouldKeepMultipleCardsInBothSidesWithoutDuplicates() {
        var wallet = TestData.wallet();
        var first = new CreditCard();
        var second = new CreditCard();
        first.setWallet(wallet);
        second.setWallet(wallet);
        first.setWallet(wallet);
        assertEquals(List.of(first, second), wallet.getCreditCards());
        assertSame(wallet, first.getWallet());
        assertSame(wallet, second.getWallet());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "1.001", "10000000000000"})
    void validate_WhenCreditLimitIsInvalid_ShouldReject(String limit) {
        var card = card();
        card.setCreditLimit(new BigDecimal(limit));
        assertThrows(IllegalArgumentException.class, card::validate);
    }

    @Test
    void validate_WhenCreditLimitIsMissing_ShouldReject() {
        var card = card();
        card.setCreditLimit(null);
        assertThrows(IllegalArgumentException.class, card::validate);
    }

    @Test
    void purchase_WhenPaidWithCredit_ShouldStillConsumeLimit() {
        var card = card();
        card.setCreditLimit(new BigDecimal("100.00"));
        var existing = purchase(card, LocalDate.of(2026, 12, 3), "60.00");
        existing.validate();
        existing.attachToCreditCard();
        assertEquals(Status.PAID, existing.getStatus());
        var paid = purchase(card, LocalDate.of(2026, 12, 3), "30.00");
        paid.setStatus(Status.PAID);
        paid.validate();
        paid.attachToCreditCard();
        assertEquals(new BigDecimal("90.00"), card.getUsedLimit());
        assertEquals(new BigDecimal("10.00"), card.getAvailableLimit());
        assertThrows(IllegalArgumentException.class,
                () -> purchase(card, LocalDate.of(2026, 12, 3), "10.01").validate());
        var exact = purchase(card, LocalDate.of(2026, 12, 3), "10.00");
        exact.validate();
        exact.attachToCreditCard();
        assertEquals(new BigDecimal("0.00"), card.getAvailableLimit());
    }

    @Test
    void revise_WhenPurchaseStatusChanges_ShouldNotReleaseLimit() {
        var card = card();
        card.setCreditLimit(new BigDecimal("100.00"));
        var original = purchase(card, LocalDate.of(2026, 12, 3), "60.00");
        original.attachToCreditCard();
        var revision = purchase(card, LocalDate.of(2026, 12, 3), "100.00");
        original.revise(revision);
        assertEquals(new BigDecimal("100.00"), card.getUsedLimit());
        revision.setAmount(new BigDecimal("100.01"));
        assertThrows(IllegalArgumentException.class, () -> original.revise(revision));
        revision.setAmount(new BigDecimal("100.00"));
        revision.setStatus(Status.UNPAID);
        original.revise(revision);
        assertEquals(Status.PAID, original.getStatus());
        assertEquals(new BigDecimal("0.00"), card.getAvailableLimit());
    }

    @Test
    void revise_WhenTargetCardHasInsufficientLimit_ShouldPreserveSourceCard() {
        var first = card();
        var second = card();
        second.setWallet(first.getWallet());
        second.setCreditLimit(new BigDecimal("10.00"));
        var original = purchase(first, LocalDate.of(2026, 12, 3), "60.00");
        original.attachToCreditCard();
        var revision = purchase(second, LocalDate.of(2026, 12, 3), "60.00");
        assertThrows(IllegalArgumentException.class, () -> original.revise(revision));
        assertSame(first, original.getCreditCard());
        assertEquals(new BigDecimal("60.00"), first.getUsedLimit());
        assertEquals(new BigDecimal("0.00"), second.getUsedLimit());
        second.changeCreditLimit(new BigDecimal("100.00"));
        original.revise(revision);
        assertEquals(new BigDecimal("0.00"), first.getUsedLimit());
        assertEquals(new BigDecimal("60.00"), second.getUsedLimit());
    }

    @Test
    void changeCreditLimit_ShouldRejectLessThanCommittedExpensesAndAllowExactAmount() {
        var card = card();
        purchase(card, LocalDate.of(2026, 12, 3), "60.00").attachToCreditCard();
        assertThrows(IllegalArgumentException.class, () -> card.changeCreditLimit(new BigDecimal("59.99")));
        assertEquals(new BigDecimal("1000.00"), card.getCreditLimit());
        card.changeCreditLimit(new BigDecimal("60.00"));
        assertEquals(new BigDecimal("0.00"), card.getAvailableLimit());
    }

    @Test
    void legacyCardWithoutLimit_ShouldBlockUnpaidPurchasesAndAllowSettlement() {
        var card = card();
        card.setCreditLimit(null);
        var existing = purchase(card, LocalDate.of(2026, 12, 3), "60.00");
        existing.attachToCreditCard();
        assertNull(card.getAvailableLimit());
        assertThrows(IllegalArgumentException.class,
                () -> purchase(card, LocalDate.of(2026, 12, 3), "1.00").validate());
        var paid = purchase(card, LocalDate.of(2026, 12, 3), "60.00");
        paid.setStatus(Status.PAID);
        existing.revise(paid);
        assertEquals(new BigDecimal("60.00"), card.getUsedLimit());
        card.changeCreditLimit(new BigDecimal("100.00"));
        assertEquals(new BigDecimal("40.00"), card.getAvailableLimit());
    }

    @Test
    void revise_ShouldUpdateFieldsAndBlockBankChangeWhenLinked() {
        var card = card();
        card.revise("Updated Card", Bank.ITAU, 15, new BigDecimal("2500.00"), false);
        assertEquals("Updated Card", card.getName());
        assertEquals(Bank.ITAU, card.getBank());
        assertEquals(15, card.getPaymentDay());
        assertEquals(new BigDecimal("2500.00"), card.getCreditLimit());

        assertThrows(IllegalStateException.class,
                () -> card.revise("Updated Card", Bank.NUBANK, 15, new BigDecimal("2500.00"), true));
        assertThrows(IllegalStateException.class,
                () -> card.revise("Updated Card", Bank.ITAU, 20, new BigDecimal("3000.00"), true));
        card.revise("Renamed Linked Card", Bank.ITAU, 15, new BigDecimal("3000.00"), true);
        assertEquals("Renamed Linked Card", card.getName());
        assertEquals(15, card.getPaymentDay());
    }

    @Test
    void splitAmount_ShouldPreserveExactTotalWithCentDistribution() {
        var parts = CreditCard.splitAmount(new BigDecimal("100.00"), 3);
        assertEquals(List.of(new BigDecimal("33.34"), new BigDecimal("33.33"), new BigDecimal("33.33")), parts);
        assertEquals(new BigDecimal("100.00"), parts.stream().reduce(BigDecimal.ZERO, BigDecimal::add));
        assertThrows(IllegalArgumentException.class,
                () -> CreditCard.splitAmount(new BigDecimal("0.02"), 3));
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 4, 5, 10, 28, 30, 31})
    void installmentDates_ShouldPlaceEachInstallmentInConsecutiveInvoices(int paymentDay) {
        var card = card();
        card.setPaymentDay(paymentDay);
        var purchaseDate = LocalDate.of(2027, 1, 28);
        var dates = card.installmentDates(purchaseDate, 6);
        assertEquals(6, dates.size());
        var firstInvoiceMonth = YearMonth.from(card.paymentDateForPurchase(purchaseDate));
        for (int i = 0; i < dates.size(); i++) {
            var expectedInvoiceMonth = firstInvoiceMonth.plusMonths(i);
            var actualInvoiceMonth = YearMonth.from(card.paymentDateForPurchase(dates.get(i)));
            assertEquals(expectedInvoiceMonth, actualInvoiceMonth,
                    "Installment " + (i + 1) + " for paymentDay=" + paymentDay);
        }
    }

    @Test
    void invoice_ShouldComputePaidAndUnpaidTotals() {
        var card = card();
        card.setPaymentDay(10);
        var paid = purchase(card, LocalDate.of(2026, 12, 10), "40.00");
        paid.setStatus(Status.PAID);
        var unpaid = purchase(card, LocalDate.of(2026, 12, 15), "60.00");
        unpaid.setStatus(Status.UNPAID);
        var invoice = card.invoice(YearMonth.of(2027, 1), List.of(paid, unpaid));
        assertEquals(new BigDecimal("100.00"), invoice.getTotal());
        assertEquals(new BigDecimal("0.00"), invoice.getPaidTotal());
        assertEquals(new BigDecimal("100.00"), invoice.getUnpaidTotal());
    }
}
