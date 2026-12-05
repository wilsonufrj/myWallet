package br.project.mywallet.domain.model;

import br.project.mywallet.domain.enums.InvoiceStatus;

import br.project.mywallet.domain.enums.RecurringOccurrenceState;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "recurring_occurrence", uniqueConstraints =
        @UniqueConstraint(name = "uk_occurrence_recurring_month", columnNames = {"recurring_transaction_id", "month_id"}))
public class RecurringOccurrence {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recurring_transaction_id", nullable = false, updatable = false)
    private RecurringTransaction recurringTransaction;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "month_id", nullable = false, updatable = false)
    private Month month;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "transaction_id", unique = true)
    private Transaction transaction;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RecurringOccurrenceState state = RecurringOccurrenceState.MANAGED;

    protected RecurringOccurrence() { }

    public RecurringOccurrence(RecurringTransaction recurringTransaction, Month month, Transaction transaction) {
        if (transaction == null || !month.getUuid().equals(transaction.getMonth().getUuid())
                || !recurringTransaction.getWallet().getUuid().equals(month.getWallet().getUuid())) {
            throw new IllegalArgumentException("Occurrence relationships must belong to the same month and wallet");
        }
        this.recurringTransaction = recurringTransaction;
        this.month = month;
        this.transaction = transaction;
        transaction.setRecurringOccurrence(this);
    }

    @JsonIgnore
    public Long getId() { return id; }
    public UUID getUuid() { return uuid; }
    public RecurringTransaction getRecurringTransaction() { return recurringTransaction; }
    public Month getMonth() { return month; }
    public Transaction getTransaction() { return transaction; }
    public RecurringOccurrenceState getState() { return state; }

    public boolean canSynchronize() {
        return state == RecurringOccurrenceState.MANAGED && transaction != null
                && (transaction.getCreditCardInvoice() == null
                    || transaction.getCreditCardInvoice().getStatus() != InvoiceStatus.PAID);
    }

    public void override() {
        if (state != RecurringOccurrenceState.SKIPPED) {
            state = RecurringOccurrenceState.OVERRIDDEN;
        }
    }

    public void skip() {
        state = RecurringOccurrenceState.SKIPPED;
        if (transaction != null) {
            transaction.setRecurringOccurrence(null);
            transaction = null;
        }
    }
}
