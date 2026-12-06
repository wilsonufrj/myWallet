package br.project.mywallet.application.recurringtransaction.usecase;

import br.project.mywallet.application.month.query.FinancialCalendar;
import br.project.mywallet.domain.enums.*;
import br.project.mywallet.domain.model.*;
import br.project.mywallet.infrastructure.persistence.*;
import br.project.mywallet.support.TestData;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RecurringTransactionSynchronizerTest {
    @Mock IRecurringTransactionRepository recurring;
    @Mock IRecurringOccurrenceRepository occurrences;
    @Mock ITransactionRepository transactions;
    @Mock IMonthRepository months;
    @Mock FinancialCalendar calendar;
    RecurringTransactionSynchronizer synchronizer;
    RecurringTransaction rule;

    @BeforeEach
    void setUp() {
        rule = TestData.recurring();
        synchronizer = new RecurringTransactionSynchronizer(recurring, occurrences, transactions, months, calendar, org.mockito.Mockito.mock(br.project.mywallet.application.creditcard.usecase.CreditCardInvoiceLifecycle.class));
    }

    private Month month(String name, int year) {
        return new Month(name, year, rule.getWallet(), new ArrayList<>());
    }

    private void existingMonths(Month... values) {
        when(calendar.currentMonth()).thenReturn(YearMonth.of(2026, 12));
        when(months.findAllByWallet_UuidAndWallet_Owner_Uuid(rule.getWallet().getUuid(), rule.getWallet().getOwner().getUuid()))
                .thenReturn(List.of(values));
    }

    @Test
    void populate_WhenCreatingYearAfterRegistration_ShouldGenerateEveryMonthOnce() {
        var year = new WalletYear(rule.getWallet(), 2028);
        year.fillMonths();
        when(recurring.findAllByActiveTrueAndWallet_UuidAndWallet_Owner_Uuid(
                rule.getWallet().getUuid(), rule.getWallet().getOwner().getUuid())).thenReturn(List.of(rule));
        Map<UUID, RecurringOccurrence> saved = new HashMap<>();
        when(occurrences.findByRecurringTransaction_UuidAndMonth_Uuid(any(), any()))
                .thenAnswer(call -> Optional.ofNullable(saved.get(call.getArgument(1))));
        when(occurrences.save(any())).thenAnswer(call -> {
            RecurringOccurrence occurrence = call.getArgument(0);
            saved.put(occurrence.getMonth().getUuid(), occurrence);
            return occurrence;
        });

        synchronizer.populate(year.getMonths());
        rule.setAmount(new BigDecimal("60.00"));
        synchronizer.populate(year.getMonths());

        for (Month month : year.getMonths()) {
            assertEquals(1, month.getTransactions().size());
            assertEquals(new BigDecimal("40.00"), month.getTransactions().get(0).getAmount());
        }
        assertEquals(29, year.getMonths().get(1).getTransactions().get(0).getDate().getDayOfMonth());
        verify(transactions, times(12)).save(any());
    }

    @Test
    void populate_ShouldStartInRegistrationMonthAndReachLatestExistingMonth() {
        var before = month("NOVEMBER", 2026);
        var registration = month("DECEMBER", 2026);
        var nextYear = month("JANUARY", 2027);
        var latest = month("DECEMBER", 2030);
        when(recurring.findAllByActiveTrueAndWallet_UuidAndWallet_Owner_Uuid(
                rule.getWallet().getUuid(), rule.getWallet().getOwner().getUuid())).thenReturn(List.of(rule));

        synchronizer.populate(List.of(latest, before, nextYear, registration));

        assertTrue(before.getTransactions().isEmpty());
        assertEquals(1, registration.getTransactions().size());
        assertEquals(1, nextYear.getTransactions().size());
        assertEquals(1, latest.getTransactions().size());
        verify(transactions, times(3)).save(any());
    }

    @Test
    void synchronize_WhenClockAdvances_ShouldRepairMissingMonthsAfterRegistrationAndPreserveHistory() {
        var registration = month("DECEMBER", 2026);
        var missing = month("JANUARY", 2027);
        var current = month("FEBRUARY", 2027);
        var snapshot = rule.generate(registration);
        var occurrence = new RecurringOccurrence(rule, registration, snapshot);
        when(occurrences.findByRecurringTransaction_UuidAndMonth_Uuid(rule.getUuid(), registration.getUuid()))
                .thenReturn(Optional.of(occurrence));
        existingMonths(registration, missing, current);
        when(calendar.currentMonth()).thenReturn(YearMonth.of(2027, 2));
        rule.setAmount(new BigDecimal("60.00"));

        synchronizer.synchronize(rule);

        assertEquals(new BigDecimal("40.00"), snapshot.getAmount());
        assertEquals(1, missing.getTransactions().size());
        assertEquals(1, current.getTransactions().size());
        verify(transactions, times(2)).save(any());
    }

    @Test
    void populate_ShouldPreserveExistingManagedOverriddenAndSkippedOccurrences() {
        var managed = month("JANUARY", 2027);
        var overridden = month("FEBRUARY", 2027);
        var skipped = month("MARCH", 2027);
        for (Month month : List.of(managed, overridden, skipped)) {
            var transaction = rule.generate(month);
            var occurrence = new RecurringOccurrence(rule, month, transaction);
            if (month == overridden) occurrence.override();
            if (month == skipped) occurrence.skip();
            when(occurrences.findByRecurringTransaction_UuidAndMonth_Uuid(rule.getUuid(), month.getUuid()))
                    .thenReturn(Optional.of(occurrence));
        }
        when(recurring.findAllByActiveTrueAndWallet_UuidAndWallet_Owner_Uuid(
                rule.getWallet().getUuid(), rule.getWallet().getOwner().getUuid())).thenReturn(List.of(rule));
        rule.setAmount(new BigDecimal("60.00"));

        synchronizer.populate(List.of(managed, overridden, skipped));

        verifyNoInteractions(transactions);
        verify(occurrences, never()).save(any());
    }

    @Test
    void synchronize_ShouldGenerateCurrentAndFutureMonthsOnceAndSkipHistory() {
        var past = month("NOVEMBER", 2026);
        var current = month("DECEMBER", 2026);
        var future = month("JANUARY", 2027);
        existingMonths(past, current, future);
        Map<UUID, RecurringOccurrence> saved = new HashMap<>();
        when(occurrences.findByRecurringTransaction_UuidAndMonth_Uuid(any(), any()))
                .thenAnswer(call -> Optional.ofNullable(saved.get(call.getArgument(1))));
        when(occurrences.save(any())).thenAnswer(call -> {
            RecurringOccurrence occurrence = call.getArgument(0);
            saved.put(occurrence.getMonth().getUuid(), occurrence);
            return occurrence;
        });
        synchronizer.synchronize(rule);
        synchronizer.synchronize(rule);
        assertTrue(past.getTransactions().isEmpty());
        assertEquals(1, current.getTransactions().size());
        assertEquals(1, future.getTransactions().size());
        verify(transactions, times(2)).save(any());
        assertNotEquals(current.getTransactions().get(0).getUuid(), future.getTransactions().get(0).getUuid());
    }

    @Test
    void synchronize_ShouldUpdatePaidManagedOccurrencesAndPreserveOverridesAndSkips() {
        var current = month("DECEMBER", 2026);
        var transaction = rule.generate(current);
        var occurrence = new RecurringOccurrence(rule, current, transaction);
        existingMonths(current);
        when(occurrences.findByRecurringTransaction_UuidAndMonth_Uuid(rule.getUuid(), current.getUuid()))
                .thenReturn(Optional.of(occurrence));
        transaction.setStatus(Status.PAID);
        rule.setAmount(new BigDecimal("60.00"));
        synchronizer.synchronize(rule);
        assertEquals(new BigDecimal("60.00"), transaction.getAmount());
        assertEquals(Status.PAID, transaction.getStatus());
        occurrence.override();
        rule.setAmount(new BigDecimal("80.00"));
        synchronizer.synchronize(rule);
        assertEquals(new BigDecimal("60.00"), transaction.getAmount());
        occurrence.skip();
        synchronizer.synchronize(rule);
        verifyNoInteractions(transactions);
    }

    @Test
    void synchronize_WhenManaged_ShouldUpdateSnapshotWithoutChangingIdentity() {
        var current = month("DECEMBER", 2026);
        var transaction = rule.generate(current);
        var uuid = transaction.getUuid();
        var occurrence = new RecurringOccurrence(rule, current, transaction);
        existingMonths(current);
        when(occurrences.findByRecurringTransaction_UuidAndMonth_Uuid(rule.getUuid(), current.getUuid()))
                .thenReturn(Optional.of(occurrence));
        rule.setAmount(new BigDecimal("60.00"));
        rule.setDayOfMonth(10);
        synchronizer.synchronize(rule);
        assertEquals(new BigDecimal("60.00"), transaction.getAmount());
        assertEquals(10, transaction.getDate().getDayOfMonth());
        assertEquals(uuid, transaction.getUuid());
        assertEquals(RecurringOccurrenceState.MANAGED, occurrence.getState());
    }

    @Test
    void synchronize_WhenDeleted_ShouldRemoveOnlyManagedPendingTransactions() {
        var current = month("DECEMBER", 2026);
        var transaction = rule.generate(current);
        current.getTransactions().add(transaction);
        var occurrence = new RecurringOccurrence(rule, current, transaction);
        existingMonths(current);
        when(occurrences.findByRecurringTransaction_UuidAndMonth_Uuid(rule.getUuid(), current.getUuid()))
                .thenReturn(Optional.of(occurrence));
        rule.deactivate();
        synchronizer.synchronize(rule);
        assertEquals(RecurringOccurrenceState.SKIPPED, occurrence.getState());
        assertNull(occurrence.getTransaction());
        assertTrue(current.getTransactions().isEmpty());
        var order = inOrder(occurrences, transactions);
        order.verify(occurrences).saveAndFlush(occurrence);
        order.verify(transactions).delete(transaction);
    }
}
