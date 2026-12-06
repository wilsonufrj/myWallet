package br.project.mywallet.application.recurringtransaction.usecase;

import br.project.mywallet.application.creditcard.usecase.CreditCardInvoiceLifecycle;

import br.project.mywallet.application.month.query.FinancialCalendar;
import br.project.mywallet.domain.model.*;
import br.project.mywallet.infrastructure.persistence.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Call only while holding the wallet write lock, in the caller's transaction. */
@Component
@Transactional(propagation = Propagation.MANDATORY)
public class RecurringTransactionSynchronizer {
    private final CreditCardInvoiceLifecycle invoiceLifecycle;
    private final IRecurringTransactionRepository recurring;
    private final IRecurringOccurrenceRepository occurrences;
    private final ITransactionRepository transactions;
    private final IMonthRepository months;
    private final FinancialCalendar calendar;

    public RecurringTransactionSynchronizer(IRecurringTransactionRepository recurring,
            IRecurringOccurrenceRepository occurrences, ITransactionRepository transactions,
            IMonthRepository months, FinancialCalendar calendar,
            CreditCardInvoiceLifecycle invoiceLifecycle) {
        this.invoiceLifecycle = invoiceLifecycle;
        this.recurring = recurring;
        this.occurrences = occurrences;
        this.transactions = transactions;
        this.months = months;
        this.calendar = calendar;
    }

    public void populate(Month month) {
        populate(java.util.List.of(month));
    }

    public void populate(java.util.List<Month> candidates) {
        if (candidates.isEmpty()) return;
        Wallet wallet = candidates.get(0).getWallet();
        var rules = recurring.findAllByActiveTrueAndWallet_UuidAndWallet_Owner_Uuid(
                wallet.getUuid(), wallet.getOwner().getUuid());
        for (Month month : java.util.List.copyOf(candidates)) {
            if (!wallet.getUuid().equals(month.getWallet().getUuid())) {
                throw new IllegalArgumentException("Months must belong to the same wallet");
            }
            rules.forEach(rule -> synchronize(rule, month, false));
        }
        invoiceLifecycle.synchronize(wallet);
    }

    public void synchronize(RecurringTransaction rule) {
        var currentMonth = calendar.currentMonth();
        months.findAllByWallet_UuidAndWallet_Owner_Uuid(rule.getWallet().getUuid(), rule.getWallet().getOwner().getUuid())
                .stream().sorted(java.util.Comparator.comparing(Month::period))
                .forEach(month -> synchronize(rule, month, !month.period().isBefore(currentMonth)));
        invoiceLifecycle.synchronize(rule.getWallet());
    }

    private void synchronize(RecurringTransaction rule, Month month, boolean updateExisting) {
        if (!rule.appliesTo(month)) return;
        var existing = occurrences.findByRecurringTransaction_UuidAndMonth_Uuid(rule.getUuid(), month.getUuid());
        if (existing.isEmpty()) {
            if (rule.isActive()) {
                Transaction transaction = rule.generate(month);
                month.getTransactions().add(transaction);
                transactions.save(transaction);
                var occurrence = new RecurringOccurrence(rule, month, transaction);
                month.getRecurringOccurrences().add(occurrence);
                occurrences.save(occurrence);
            }
            return;
        }
        if (!updateExisting) return;
        RecurringOccurrence occurrence = existing.get();
        if (!occurrence.canSynchronize()) {
            return;
        }
        Transaction transaction = occurrence.getTransaction();
        if (rule.isActive()) {
            rule.applyTo(transaction, month);
        } else {
            if (transaction.getStatus() == br.project.mywallet.domain.enums.Status.PAID) {
                return;
            }
            occurrence.skip();
            // Release the owning FK before orphan-removal deletes the transaction.
            occurrences.saveAndFlush(occurrence);
            month.getTransactions().remove(transaction);
            transaction.detachFromCreditCard();
            transaction.setCreditCardInvoice(null);
            transactions.delete(transaction);
        }
    }
}
