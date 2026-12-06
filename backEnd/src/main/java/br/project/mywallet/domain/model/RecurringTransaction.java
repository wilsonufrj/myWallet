package br.project.mywallet.domain.model;

import br.project.mywallet.domain.enums.*;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

@Entity
@Table(name = "recurring_transaction")
public class RecurringTransaction {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "wallet_id", nullable = false, updatable = false)
    private Wallet wallet;

    @Column(nullable = false)
    private String description;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private RecurringCategory category;

    @Column(name = "day_of_month", nullable = false)
    private Integer dayOfMonth;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Bank bank;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", nullable = false)
    private PaymentMethod paymentMethod;

    @Enumerated(EnumType.STRING)
    @Column(name = "transaction_type", nullable = false)
    private TransactionType transactionType;

    @Column(name = "responsible_person", nullable = false)
    private String responsiblePerson;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "start_month", nullable = false, updatable = false)
    private LocalDate startMonth;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "credit_card_id")
    @JsonIgnore
    private CreditCard creditCard;

    @JsonIgnore
    public Long getId() { return id; }
    public UUID getUuid() { return uuid; }
    public Wallet getWallet() { return wallet; }
    public void setWallet(Wallet wallet) {
        if (this.wallet != null && (wallet == null || !this.wallet.getUuid().equals(wallet.getUuid()))) {
            throw new IllegalArgumentException("Recurring transaction wallet cannot be changed");
        }
        this.wallet = wallet;
    }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public RecurringCategory getCategory() { return category; }
    public void setCategory(RecurringCategory category) { this.category = category; }
    public Integer getDayOfMonth() { return dayOfMonth; }
    public void setDayOfMonth(Integer dayOfMonth) { this.dayOfMonth = dayOfMonth; }
    public Bank getBank() { return bank; }
    public void setBank(Bank bank) { this.bank = bank; }
    public PaymentMethod getPaymentMethod() { return paymentMethod; }
    public void setPaymentMethod(PaymentMethod paymentMethod) { this.paymentMethod = paymentMethod; }
    public TransactionType getTransactionType() { return transactionType; }
    public void setTransactionType(TransactionType transactionType) { this.transactionType = transactionType; }
    public String getResponsiblePerson() { return responsiblePerson; }
    public void setResponsiblePerson(String responsiblePerson) { this.responsiblePerson = responsiblePerson; }
    public boolean isActive() { return active; }
    public YearMonth getStartMonth() { return startMonth == null ? null : YearMonth.from(startMonth); }

    public void startIn(YearMonth month) {
        DomainValidation.required(month, "Start month");
        WalletYear.validateYear(month.getYear());
        if (startMonth != null && !getStartMonth().equals(month)) {
            throw new IllegalArgumentException("Recurring transaction start month cannot be changed");
        }
        startMonth = month.atDay(1);
    }

    public boolean appliesTo(Month month) {
        DomainValidation.required(startMonth, "Start month");
        return !month.period().isBefore(getStartMonth());
    }
    public boolean isIncome() { return category != null && category.isIncome(); }
    public void deactivate() { active = false; }
    @JsonIgnore
    public CreditCard getCreditCard() { return creditCard; }
    public void setCreditCard(CreditCard creditCard) { this.creditCard = creditCard; }

    public void validate() {
        DomainValidation.required(wallet, "Wallet");
        DomainValidation.required(startMonth, "Start month");
        DomainValidation.text(description, "Description", 255);
        amount = DomainValidation.money(amount, "Amount");
        DomainValidation.required(category, "Category");
        DomainValidation.required(dayOfMonth, "Day of month");
        if (dayOfMonth < 1 || dayOfMonth > 31) {
            throw new IllegalArgumentException("Day of month must be between 1 and 31");
        }
        DomainValidation.required(bank, "Bank");
        DomainValidation.text(responsiblePerson, "Responsible person", 255);
        category.validate(isIncome(), transactionType, paymentMethod, 1);
        if (creditCard != null) {
            if (category != RecurringCategory.NON_NEGOTIABLE_LUXURY
                    || transactionType != TransactionType.CREDIT
                    || paymentMethod != PaymentMethod.CARD) {
                throw new IllegalArgumentException("A credit card recurring transaction must be a non-negotiable luxury credit card expense");
            }
            if (!creditCard.getWallet().getUuid().equals(wallet.getUuid())) {
                throw new IllegalArgumentException("Credit card and recurring transaction must belong to the same wallet");
            }
            if (bank != creditCard.getBank()) {
                throw new IllegalArgumentException("Recurring transaction bank must match the credit card bank");
            }
        }
    }

    public void requireCreditCardForExpense() {
        if (transactionType == TransactionType.CREDIT && creditCard == null) {
            throw new IllegalArgumentException("A credit card is required for credit recurring expenses");
        }
    }

    public RecurringTransaction copyTo(Wallet targetWallet) { return copyTo(targetWallet, null); }

    public RecurringTransaction copyTo(Wallet targetWallet, CreditCard targetCard) {
        return copyTo(targetWallet, targetCard, getStartMonth());
    }

    public RecurringTransaction copyTo(Wallet targetWallet, CreditCard targetCard, YearMonth creationMonth) {
        DomainValidation.required(targetWallet, "Target wallet");
        if (wallet.getUuid().equals(targetWallet.getUuid())) {
            throw new IllegalArgumentException("Target wallet must be different from the source wallet");
        }
        if (!active) {
            throw new IllegalArgumentException("Only active recurring transactions can be cloned");
        }
        RecurringTransaction copy = new RecurringTransaction();
        copy.startIn(creationMonth);
        copy.setWallet(targetWallet);
        copy.setDescription(description);
        copy.setAmount(amount);
        copy.setCategory(category);
        copy.setDayOfMonth(dayOfMonth);
        copy.setBank(bank);
        copy.setPaymentMethod(paymentMethod);
        copy.setTransactionType(transactionType);
        copy.setResponsiblePerson(responsiblePerson);
        if (transactionType == TransactionType.CREDIT && targetCard != null) {
            copy.setCreditCard(targetCard);
            copy.setBank(targetCard.getBank());
        }
        copy.validate();
        return copy;
    }

    public Transaction generate(Month month) {
        Transaction transaction = new Transaction();
        applyTo(transaction, month);
        return transaction;
    }

    public void applyTo(Transaction transaction, Month month) {
        transaction.requireMutablePurchase();
        validate();
        if (!wallet.getUuid().equals(month.getWallet().getUuid())) {
            throw new IllegalArgumentException("Month must belong to the recurring transaction wallet");
        }
        if (!appliesTo(month)) {
            throw new IllegalArgumentException("Month cannot precede recurring transaction registration");
        }
        var period = month.period();
        transaction.detachFromCreditCard();
        transaction.setCreditCardInvoice(null);
        transaction.setMonth(month);
        transaction.setDate(period.atDay(Math.min(dayOfMonth, period.lengthOfMonth())));
        transaction.setDescription(description);
        transaction.setAmount(amount);
        transaction.setInstallments(1);
        transaction.setInstallmentNumber(1);
        transaction.setIncome(isIncome());
        transaction.setBank(bank);
        transaction.setPaymentMethod(paymentMethod);
        transaction.setTransactionType(transactionType);
        transaction.setResponsiblePerson(responsiblePerson);
        if (transaction.getStatus() == null) {
            transaction.setStatus(Status.UNPAID);
        }
        transaction.setRecurringCategory(category);
        transaction.setCreditCard(creditCard);
        transaction.validate();
        transaction.attachToCreditCard();
    }
}
