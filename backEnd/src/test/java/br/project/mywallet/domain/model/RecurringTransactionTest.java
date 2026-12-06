package br.project.mywallet.domain.model;

import br.project.mywallet.domain.enums.*;
import br.project.mywallet.support.TestData;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

class RecurringTransactionTest {
    @Test
    void generate_WhenMonthPrecedesRegistration_ShouldReject() {
        var rule = TestData.recurring();
        var before = new Month("NOVEMBER", 2026, rule.getWallet(), new ArrayList<>());
        assertFalse(rule.appliesTo(before));
        assertThrows(IllegalArgumentException.class, () -> rule.generate(before));
        assertThrows(IllegalArgumentException.class, () -> rule.startIn(java.time.YearMonth.of(2027, 1)));
        assertEquals(java.time.YearMonth.of(2026, 12), rule.getStartMonth());
    }

    @ParameterizedTest
    @CsvSource({"FIXED_EXPENSE,DEBIT,PIX", "NON_NEGOTIABLE_LUXURY,CREDIT,CARD", "RECURRING_INCOME,DEBIT,PIX"})
    void copyTo_ShouldPreserveRulesWithIndependentIdentity(RecurringCategory category, TransactionType type,
            PaymentMethod method) {
        var source = TestData.recurring();
        source.setCategory(category);
        source.setTransactionType(type);
        source.setPaymentMethod(method);
        var target = TestData.wallet();

        var copy = source.copyTo(target);

        assertNull(copy.getId());
        assertNotEquals(source.getUuid(), copy.getUuid());
        assertSame(target, copy.getWallet());
        assertEquals(source.getDescription(), copy.getDescription());
        assertEquals(source.getAmount(), copy.getAmount());
        assertEquals(source.getCategory(), copy.getCategory());
        assertEquals(source.getDayOfMonth(), copy.getDayOfMonth());
        assertEquals(source.getBank(), copy.getBank());
        assertEquals(source.getPaymentMethod(), copy.getPaymentMethod());
        assertEquals(source.getTransactionType(), copy.getTransactionType());
        assertEquals(source.getResponsiblePerson(), copy.getResponsiblePerson());
        assertEquals(source.isIncome(), copy.isIncome());
        assertTrue(copy.isActive());
        assertNotSame(target, source.getWallet());
    }

    @Test
    void copyTo_WhenLinkedToCard_ShouldLeaveCardInSourceWallet() {
        var source = TestData.recurring();
        var card = new CreditCard();
        card.setWallet(source.getWallet());
        source.setCreditCard(card);
        var copy = source.copyTo(TestData.wallet());
        assertNull(copy.getCreditCard());
        assertSame(card, source.getCreditCard());
    }

    @Test
    void copyTo_WhenTargetIsMissingOrSameWalletOrSourceInactive_ShouldReject() {
        var source = TestData.recurring();
        assertThrows(IllegalArgumentException.class, () -> source.copyTo(null));
        assertThrows(IllegalArgumentException.class, () -> source.copyTo(source.getWallet()));
        source.deactivate();
        assertThrows(IllegalArgumentException.class, () -> source.copyTo(TestData.wallet()));
    }

    @ParameterizedTest
    @CsvSource({"FIXED_EXPENSE,DEBIT,PIX,false", "NON_NEGOTIABLE_LUXURY,DEBIT,CARD,false",
            "NON_NEGOTIABLE_LUXURY,CREDIT,CARD,false", "RECURRING_INCOME,DEBIT,PIX,true",
            "RECURRING_INCOME,DEBIT,CASH,true"})
    void generate_ShouldApplyCategoryAndStartPending(RecurringCategory category, TransactionType type,
            PaymentMethod method, boolean income) {
        var rule = TestData.recurring();
        rule.setCategory(category);
        rule.setTransactionType(type);
        rule.setPaymentMethod(method);
        var month = new Month("DECEMBER", 2026, rule.getWallet(), new ArrayList<>());
        var transaction = rule.generate(month);
        assertEquals(income, transaction.getIncome());
        assertEquals(Status.UNPAID, transaction.getStatus());
        assertEquals(1, transaction.getInstallments());
        assertEquals(category, transaction.getRecurringCategory());
        assertNotEquals(rule.getUuid(), transaction.getUuid());
        assertNull(transaction.getId());
        assertSame(month, transaction.getMonth());
    }

    @ParameterizedTest
    @CsvSource({"2027,FEBRUARY,2027-02-28", "2028,FEBRUARY,2028-02-29",
            "2027,APRIL,2027-04-30", "2026,DECEMBER,2026-12-31", "2027,JANUARY,2027-01-31"})
    void generate_WhenDayDoesNotExist_ShouldUseLastDay(int year, String name, LocalDate expected) {
        var rule = TestData.recurring();
        var transaction = rule.generate(new Month(name, year, rule.getWallet(), new ArrayList<>()));
        assertEquals(expected, transaction.getDate());
    }

    @ParameterizedTest
    @CsvSource({"FIXED_EXPENSE,CREDIT,CARD", "FIXED_EXPENSE,INVESTMENT,PIX",
            "NON_NEGOTIABLE_LUXURY,CREDIT,PIX", "NON_NEGOTIABLE_LUXURY,INVESTMENT,PIX",
            "RECURRING_INCOME,CREDIT,PIX", "RECURRING_INCOME,DEBIT,CARD"})
    void validate_WhenCategoryAndPaymentDisagree_ShouldReject(RecurringCategory category, TransactionType type,
            PaymentMethod method) {
        var rule = TestData.recurring();
        rule.setCategory(category);
        rule.setTransactionType(type);
        rule.setPaymentMethod(method);
        assertThrows(IllegalArgumentException.class, rule::validate);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "1.001", "10000000000000.00"})
    void validate_WhenAmountInvalid_ShouldReject(String value) {
        var rule = TestData.recurring();
        rule.setAmount(new BigDecimal(value));
        assertThrows(IllegalArgumentException.class, rule::validate);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, 32})
    void validate_WhenDayInvalid_ShouldReject(int day) {
        var rule = TestData.recurring();
        rule.setDayOfMonth(day);
        assertThrows(IllegalArgumentException.class, rule::validate);
    }

    @Test
    void revise_ShouldKeepSnapshotAndMarkOnlyEffectiveChangesAsOverrides() {
        var rule = TestData.recurring();
        var month = new Month("DECEMBER", 2026, rule.getWallet(), new ArrayList<>());
        var transaction = rule.generate(month);
        var occurrence = new RecurringOccurrence(rule, month, transaction);
        transaction.revise(rule.generate(month));
        assertEquals(RecurringOccurrenceState.MANAGED, occurrence.getState());
        var revision = rule.generate(month);
        revision.setAmount(new BigDecimal("45.00"));
        transaction.revise(revision);
        assertEquals(RecurringOccurrenceState.OVERRIDDEN, occurrence.getState());
        rule.setCategory(RecurringCategory.FIXED_EXPENSE);
        rule.setTransactionType(TransactionType.DEBIT);
        assertEquals(RecurringCategory.NON_NEGOTIABLE_LUXURY, transaction.getRecurringCategory());
        occurrence.skip();
        assertEquals(RecurringOccurrenceState.SKIPPED, occurrence.getState());
        assertNull(occurrence.getTransaction());
        assertNull(transaction.getRecurringOccurrence());
    }

    @Test
    void revise_WhenOnlyPaymentStatusChanges_ShouldRemainManagedAndPreservePaymentOnRuleUpdate() {
        var rule = TestData.recurring();
        var month = new Month("DECEMBER", 2026, rule.getWallet(), new ArrayList<>());
        var transaction = rule.generate(month);
        var occurrence = new RecurringOccurrence(rule, month, transaction);
        var revision = rule.generate(month);
        revision.setStatus(Status.PAID);
        transaction.revise(revision);
        assertEquals(RecurringOccurrenceState.MANAGED, occurrence.getState());
        rule.setAmount(new BigDecimal("60.00"));
        rule.applyTo(transaction, month);
        assertEquals(new BigDecimal("60.00"), transaction.getAmount());
        assertEquals(Status.PAID, transaction.getStatus());
    }

    @Test
    void revise_WhenChangingRecurringMonthDateOrCategoryRules_ShouldReject() {
        var rule = TestData.recurring();
        var month = new Month("DECEMBER", 2026, rule.getWallet(), new ArrayList<>());
        var transaction = rule.generate(month);
        new RecurringOccurrence(rule, month, transaction);
        var revision = rule.generate(month);
        revision.setDate(LocalDate.of(2027, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> transaction.revise(revision));
        revision.setDate(transaction.getDate());
        revision.setIncome(true);
        assertThrows(IllegalArgumentException.class, () -> transaction.revise(revision));
        revision.setIncome(false);
        revision.setMonth(new Month("DECEMBER", 2026, rule.getWallet(), new ArrayList<>()));
        assertThrows(IllegalArgumentException.class, () -> transaction.revise(revision));
    }

    @Test
    void recurringLinkedToCreditCard_ShouldPropagateCardAndIsolateStatusOverride() {
        var rule = TestData.recurring();
        var card = new CreditCard();
        card.setWallet(rule.getWallet());
        card.setName("Nubank");
        card.setBank(Bank.NUBANK);
        card.setPaymentDay(10);
        card.setCreditLimit(new BigDecimal("500.00"));
        rule.setCreditCard(card);

        var dec = new Month("DECEMBER", 2026, rule.getWallet(), new ArrayList<>());
        var jan = new Month("JANUARY", 2027, rule.getWallet(), new ArrayList<>());
        var txDec = rule.generate(dec);
        var occDec = new RecurringOccurrence(rule, dec, txDec);
        var txJan = rule.generate(jan);
        var occJan = new RecurringOccurrence(rule, jan, txJan);

        assertSame(card, txDec.getCreditCard());
        assertSame(card, txJan.getCreditCard());
        assertEquals(new BigDecimal("80.00"), card.getUsedLimit());

        var paidRevision = rule.generate(dec);
        paidRevision.detachFromCreditCard();
        paidRevision.setStatus(Status.PAID);
        txDec.revise(paidRevision);

        assertEquals(Status.PAID, txDec.getStatus());
        assertEquals(RecurringOccurrenceState.MANAGED, occDec.getState());
        assertEquals(Status.PAID, txJan.getStatus());
        assertEquals(RecurringOccurrenceState.MANAGED, occJan.getState());
        assertEquals(new BigDecimal("80.00"), card.getUsedLimit());
    }
}
