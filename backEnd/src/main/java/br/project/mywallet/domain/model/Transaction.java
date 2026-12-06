package br.project.mywallet.domain.model;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Objects;
import jakarta.persistence.OneToOne;
import jakarta.persistence.FetchType;

import br.project.mywallet.domain.enums.*;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.UUID;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalDate;

/**
 * @author wilsonramos
 */
@Entity
@Table(name = "transaction")
public class Transaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @Column(name = "date")
    private LocalDate date;

    @Column(name = "description")
    private String description;

    @Column(name = "amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    @Column(name = "installments")
    private Integer installments;

    @Column(name = "installment_number", nullable = false)
    private Integer installmentNumber = 1;

    @Column(name = "installment_group_uuid")
    private UUID installmentGroupUuid;

    @Column(name = "installment_schedule_completed", nullable = false)
    private boolean installmentScheduleCompleted;

    @Column(name = "income")
    private Boolean income;

    @Enumerated(EnumType.STRING)
    @Column(name = "bank", nullable = false)
    private Bank bank;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", nullable = false)
    private PaymentMethod paymentMethod;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private Status status;

    @Column(name = "responsible_person", nullable = false)
    private String responsiblePerson;

    @ManyToOne
    @JoinColumn(name = "month_id", nullable = false)
    private Month month;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "credit_card_id")
    @JsonIgnore
    private CreditCard creditCard;

    @JsonIgnore
    public CreditCard getCreditCard() { return creditCard; }

    public void setCreditCard(CreditCard creditCard) {
        this.creditCard = creditCard;
    }

    public void attachToCreditCard() {
        if (creditCard != null && !creditCard.getTransactions().contains(this)) {
            creditCard.getTransactions().add(this);
        }
    }

    public void detachFromCreditCard() {
        if (creditCard != null) {
            creditCard.getTransactions().remove(this);
        }
    }

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "credit_card_invoice_id")
    @JsonIgnore
    private CreditCardInvoice creditCardInvoice;

    @OneToOne(mappedBy = "paymentTransaction", fetch = FetchType.LAZY)
    @JsonIgnore
    private CreditCardInvoice paymentInvoice;

    @JsonIgnore public CreditCardInvoice getCreditCardInvoice() { return creditCardInvoice; }
    public void setCreditCardInvoice(CreditCardInvoice invoice) {
        if (creditCardInvoice != null) creditCardInvoice.getTransactions().remove(this);
        creditCardInvoice = invoice;
        if (invoice != null && !invoice.getTransactions().contains(this)) invoice.getTransactions().add(this);
    }
    @JsonIgnore public CreditCardInvoice getPaymentInvoice() { return paymentInvoice; }
    public void setPaymentInvoice(CreditCardInvoice invoice) { paymentInvoice = invoice; }
    public boolean isInvoicePayment() { return paymentInvoice != null; }
    public InvoiceStatus getCreditCardInvoiceStatus() {
        return paymentInvoice != null ? paymentInvoice.getStatus()
                : creditCardInvoice == null ? null : creditCardInvoice.getStatus();
    }
    public UUID getCreditCardInvoiceUuid() {
        return paymentInvoice != null ? paymentInvoice.getUuid()
                : creditCardInvoice == null ? null : creditCardInvoice.getUuid();
    }
    public void requireMutablePurchase() {
        if (isInvoicePayment()) throw new br.project.mywallet.presentation.exception.ConflictException(
                "Use the invoice payment endpoint to change a generated payment");
        if (creditCardInvoice != null) creditCardInvoice.requireMutable();
    }

    @Enumerated(EnumType.STRING)
    @Column(name = "transaction_type", nullable = false)
    private TransactionType transactionType;

    @Enumerated(EnumType.STRING)
    @Column(name = "recurring_category", length = 40)
    private RecurringCategory recurringCategory;

    @OneToOne(mappedBy = "transaction", fetch = FetchType.LAZY)
    @JsonIgnore
    private RecurringOccurrence recurringOccurrence;

    public RecurringCategory getRecurringCategory() { return recurringCategory; }
    public void setRecurringCategory(RecurringCategory recurringCategory) { this.recurringCategory = recurringCategory; }
    @JsonIgnore
    public RecurringOccurrence getRecurringOccurrence() { return recurringOccurrence; }
    public void setRecurringOccurrence(RecurringOccurrence recurringOccurrence) { this.recurringOccurrence = recurringOccurrence; }

    public Transaction() {
    }

    public Transaction(Long id, LocalDate date, String description, BigDecimal amount, Integer installments, Boolean income, Bank bank, PaymentMethod paymentMethod, Status status, String responsiblePerson, Month month, TransactionType transactionType) {
        this.id = id;
        this.date = date;
        this.description = description;
        this.amount = amount;
        this.installments = installments;
        this.bank = bank;
        this.paymentMethod = paymentMethod;
        this.status = status;
        this.responsiblePerson = responsiblePerson;
        this.month = month;
        this.transactionType = transactionType;
        this.income = income;
    }

    @JsonIgnore
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public UUID getUuid() {
        return uuid;
    }

    public LocalDate getDate() {
        return date;
    }

    public void setDate(LocalDate date) {
        this.date = date;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public Integer getInstallments() {
        return installments;
    }

    public void setInstallments(Integer installments) {
        this.installments = installments;
    }

    public Integer getInstallmentNumber() {
        return installmentNumber;
    }

    public void setInstallmentNumber(Integer installmentNumber) {
        this.installmentNumber = installmentNumber;
    }

    public UUID getInstallmentGroupUuid() {
        return installmentGroupUuid;
    }

    public void setInstallmentGroupUuid(UUID installmentGroupUuid) {
        if (this.installmentGroupUuid != null && !this.installmentGroupUuid.equals(installmentGroupUuid)) {
            throw new IllegalArgumentException("Installment group cannot be changed");
        }
        this.installmentGroupUuid = installmentGroupUuid;
    }

    @JsonIgnore
    public boolean isInstallmentScheduleCompleted() { return installmentScheduleCompleted; }

    public void completeInstallmentSchedule() { installmentScheduleCompleted = true; }

    public Bank getBank() {
        return bank;
    }

    public void setBank(Bank bank) {
        this.bank = bank;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public void setPaymentMethod(PaymentMethod paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public Status getStatus() {
        return status;
    }

    public void setStatus(Status status) {
        this.status = status;
    }

    public String getResponsiblePerson() {
        return responsiblePerson;
    }

    public void setResponsiblePerson(String responsiblePerson) {
        this.responsiblePerson = responsiblePerson;
    }

    public Month getMonth() {
        return month;
    }

    public void setMonth(Month month) {
        this.month = month;
    }

    public TransactionType getTransactionType() {
        return transactionType;
    }

    public void setTransactionType(TransactionType transactionType) {
        this.transactionType = transactionType;
    }

    public Boolean getIncome() {
        return income;
    }

    public void setIncome(Boolean income) {
        this.income = income;
    }
    public Transaction copyTo(Month targetMonth) { return copyTo(targetMonth, null); }

    public Transaction copyTo(Month targetMonth, CreditCard targetCard) {
        if (isInvoicePayment()) throw new IllegalArgumentException("Invoice payments cannot be cloned");
        DomainValidation.required(targetMonth, "Target month");
        if (month.getWallet().getUuid().equals(targetMonth.getWallet().getUuid())) {
            throw new IllegalArgumentException("Target month must belong to another wallet");
        }
        Transaction copy = new Transaction(null, date, description, amount, installments, income,
                bank, paymentMethod, status, responsiblePerson, targetMonth, transactionType);
        if (transactionType == TransactionType.CREDIT) {
            copy.setCreditCard(targetCard);
            if (targetCard != null) copy.setBank(targetCard.getBank());
        }
        copy.setInstallmentNumber(installmentNumber);
        copy.validate();
        return copy;
    }

    public void revise(Transaction revision) {
        requireMutablePurchase();
        if (recurringOccurrence != null && !month.getUuid().equals(revision.month.getUuid())) {
            throw new IllegalArgumentException("A recurring transaction cannot be moved to another month");
        }
        revision.recurringCategory = recurringCategory;
        revision.installmentNumber = installmentNumber;
        revision.installmentGroupUuid = installmentGroupUuid;
        revision.validate(uuid);
        boolean changed = !Objects.equals(date, revision.date)
                || !Objects.equals(description, revision.description)
                || amount.compareTo(revision.amount) != 0
                || !Objects.equals(installments, revision.installments)
                || !Objects.equals(income, revision.income)
                || bank != revision.bank || paymentMethod != revision.paymentMethod
                || !Objects.equals(responsiblePerson, revision.responsiblePerson)
                || transactionType != revision.transactionType
                || !Objects.equals(creditCard == null ? null : creditCard.getUuid(),
                        revision.creditCard == null ? null : revision.creditCard.getUuid());
        detachFromCreditCard();
        setCreditCardInvoice(null);
        date = revision.date;
        description = revision.description;
        amount = revision.amount;
        installments = revision.installments;
        income = revision.income;
        bank = revision.bank;
        paymentMethod = revision.paymentMethod;
        status = revision.status;
        responsiblePerson = revision.responsiblePerson;
        month = revision.month;
        transactionType = revision.transactionType;
        creditCard = revision.creditCard;
        attachToCreditCard();
        if (changed && recurringOccurrence != null) {
            recurringOccurrence.override();
        }
    }

    public void requireCreditCardForExpense() {
        if (Boolean.FALSE.equals(income) && transactionType == TransactionType.CREDIT && creditCard == null) {
            throw new IllegalArgumentException("A credit card is required for credit expenses");
        }
    }

    public void validate() {
        validate(uuid);
    }

    private void validate(UUID excludedTransactionUuid) {
        DomainValidation.required(date, "Date");
        DomainValidation.required(description, "Description");
        amount = DomainValidation.money(amount, "Amount");
        DomainValidation.required(installments, "Installments");
        if (installments < 1) {
            throw new IllegalArgumentException("Installments must be at least 1");
        }
        if (installmentNumber == null) {
            installmentNumber = 1;
        }
        if (installmentNumber < 1 || installmentNumber > installments) {
            throw new IllegalArgumentException("Installment number must be between 1 and total installments");
        }
        DomainValidation.required(income, "Income");
        DomainValidation.required(bank, "Bank");
        DomainValidation.required(paymentMethod, "Payment method");
        DomainValidation.required(status, "Status");
        DomainValidation.required(responsiblePerson, "Responsible person");
        DomainValidation.required(month, "Month");
        DomainValidation.required(transactionType, "Transaction type");
        if (creditCard != null) {
            if (income || paymentMethod != PaymentMethod.CARD || transactionType != TransactionType.CREDIT) {
                throw new IllegalArgumentException("A credit card accepts only credit card expenses");
            }
            if (!creditCard.getWallet().getUuid().equals(month.getWallet().getUuid())) {
                throw new IllegalArgumentException("Credit card and transaction must belong to the same wallet");
            }
            if (bank != creditCard.getBank()) {
                throw new IllegalArgumentException("Transaction bank must match the credit card bank");
            }
            if (!YearMonth.from(date).equals(month.period())) {
                throw new IllegalArgumentException("Credit card purchase date must be within its month");
            }
            creditCard.paymentDateForPurchase(date);
            creditCard.requireAvailableLimit(amount, Status.UNPAID, excludedTransactionUuid);
            status = Status.PAID;
        }
        if (recurringCategory != null) {
            recurringCategory.validate(income, transactionType, paymentMethod, installments);
            if (!YearMonth.from(date).equals(month.period())) {
                throw new IllegalArgumentException("A recurring transaction date must remain in its month");
            }
        }
    }
}
