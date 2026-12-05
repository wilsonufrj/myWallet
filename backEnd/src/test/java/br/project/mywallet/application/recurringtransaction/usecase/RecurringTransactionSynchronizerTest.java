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
        when(calendar.currentMonth()).thenReturn(YearMonth.of(2026, 12));
    }

    private Month month(String name, int year) {
        return new Month(name, year, rule.getWallet(), new ArrayList<>());
    }

    private void existingMonths(Month... values) {
        when(months.findAllByWallet_UuidAndWallet_Owner_Uuid(rule.getWallet().getUuid(), rule.getWallet().getOwner().getUuid()))
                .thenReturn(List.of(values));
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
