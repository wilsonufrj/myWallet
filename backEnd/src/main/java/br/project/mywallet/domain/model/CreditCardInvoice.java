package br.project.mywallet.domain.model;

import br.project.mywallet.domain.enums.Bank;
import br.project.mywallet.domain.enums.InvoiceStatus;
import br.project.mywallet.domain.enums.Status;
import br.project.mywallet.presentation.exception.ConflictException;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "credit_card_invoice", uniqueConstraints = @UniqueConstraint(
        name = "uk_invoice_card_payment", columnNames = {"credit_card_id", "payment_date"}))
public class CreditCardInvoice {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "credit_card_id", nullable = false, updatable = false)
    private CreditCard creditCard;
    @Column(name = "card_name", nullable = false)
    private String cardName;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Bank bank;
    @Column(name = "period_start", nullable = false, updatable = false)
    private LocalDate periodStart;
    @Column(name = "closing_date", nullable = false, updatable = false)
    private LocalDate closingDate;
    @Column(name = "payment_date", nullable = false, updatable = false)
    private LocalDate paymentDate;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private InvoiceStatus status = InvoiceStatus.OPEN;
    @OneToMany(mappedBy = "creditCardInvoice")
    @OrderBy("date ASC, uuid ASC")
    private List<Transaction> transactions = new ArrayList<>();
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "payment_transaction_id", unique = true)
    private Transaction paymentTransaction;
    @Transient
    private UUID previewCardUuid;

    protected CreditCardInvoice() { }

    public CreditCardInvoice(UUID cardUuid, String cardName, Bank bank, LocalDate periodStart,
            LocalDate closingDate, LocalDate paymentDate, List<Transaction> purchases) {
        this.previewCardUuid = cardUuid;
        this.cardName = cardName;
        this.bank = bank;
        this.periodStart = periodStart;
        this.closingDate = closingDate;
        this.paymentDate = paymentDate;
        this.transactions = new ArrayList<>(purchases);
    }

    public CreditCardInvoice(CreditCard card, CreditCardInvoice cycle) {
        this(card.getUuid(), card.getName(), card.getBank(), cycle.periodStart(),
                cycle.closingDate(), cycle.paymentDate(), List.of());
        this.creditCard = card;
    }

    @JsonIgnore public Long getId() { return id; }
    public UUID getUuid() { return uuid; }
    public CreditCard getCreditCard() { return creditCard; }
    public UUID getCreditCardUuid() { return creditCard == null ? previewCardUuid : creditCard.getUuid(); }
    public String getCardName() { return cardName; }
    public Bank getBank() { return bank; }
    public LocalDate getPeriodStart() { return periodStart; }
    public LocalDate getClosingDate() { return closingDate; }
    public LocalDate getPaymentDate() { return paymentDate; }
    public InvoiceStatus getStatus() { return status; }
    public List<Transaction> getTransactions() { return transactions; }
    public Transaction getPaymentTransaction() { return paymentTransaction; }
    public UUID getPaymentTransactionUuid() { return paymentTransaction == null ? null : paymentTransaction.getUuid(); }
    public UUID creditCardUuid() { return getCreditCardUuid(); }
    public String cardName() { return cardName; }
    public Bank bank() { return bank; }
    public LocalDate periodStart() { return periodStart; }
    public LocalDate closingDate() { return closingDate; }
    public LocalDate paymentDate() { return paymentDate; }
    public List<Transaction> transactions() { return List.copyOf(transactions); }

    public BigDecimal getTotal() {
        return transactions.stream().map(Transaction::getAmount).reduce(new BigDecimal("0.00"), BigDecimal::add);
    }
    public BigDecimal getPaidTotal() { return status == InvoiceStatus.PAID ? getTotal() : new BigDecimal("0.00"); }
    public BigDecimal getUnpaidTotal() { return status == InvoiceStatus.PAID ? new BigDecimal("0.00") : getTotal(); }
    public boolean contains(LocalDate date) { return !date.isBefore(periodStart) && !date.isAfter(closingDate); }
    public void requireMutable() {
        if (status == InvoiceStatus.PAID) throw new ConflictException("Paid credit card invoices cannot be changed");
    }
    public void close(LocalDate today) {
        if (status == InvoiceStatus.OPEN && today.isAfter(closingDate)) status = InvoiceStatus.CLOSED;
    }
    public Transaction createPayment(Month month) {
        requireMutable();
        if (status != InvoiceStatus.CLOSED || transactions.isEmpty()) {
            throw new ConflictException("Only a closed nonempty invoice can generate a payment");
        }
        if (!creditCard.getWallet().getUuid().equals(month.getWallet().getUuid())
                || !java.time.YearMonth.from(paymentDate).equals(month.period())) {
            throw new IllegalArgumentException("Invoice payment must belong to its wallet and payment month");
        }
        String description = "Invoice payment - " + cardName;
        if (description.length() > 255) description = description.substring(0, 255);
        Transaction payment = new Transaction(null, paymentDate, description, getTotal(), 1, false, bank,
                br.project.mywallet.domain.enums.PaymentMethod.PIX, Status.UNPAID,
                creditCard.getWallet().getOwner().getName(), month,
                br.project.mywallet.domain.enums.TransactionType.DEBIT);
        payment.validate();
        return payment;
    }

    public void attachPayment(Transaction payment) {
        requireMutable();
        this.paymentTransaction = payment;
        if (payment != null) payment.setPaymentInvoice(this);
    }
    public void changePaymentStatus(Status paymentStatus) {
        DomainValidation.required(paymentStatus, "Status");
        if (status == InvoiceStatus.OPEN || paymentTransaction == null || transactions.isEmpty()) {
            throw new ConflictException("Only a closed invoice with purchases can be paid");
        }
        status = paymentStatus == Status.PAID ? InvoiceStatus.PAID : InvoiceStatus.CLOSED;
        paymentTransaction.setStatus(paymentStatus);
    }
}
