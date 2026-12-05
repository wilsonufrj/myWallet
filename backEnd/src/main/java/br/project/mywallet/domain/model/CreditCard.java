package br.project.mywallet.domain.model;

import br.project.mywallet.domain.enums.InvoiceStatus;

import br.project.mywallet.domain.enums.Bank;
import br.project.mywallet.domain.enums.Status;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.YearMonth;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "credit_card")
public class CreditCard {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Bank bank;

    @Column(name = "payment_day", nullable = false)
    private Integer paymentDay;

    @Column(name = "closing_days_before_payment", nullable = false, updatable = false)
    private Integer closingDaysBeforePayment = 7;

    @Column(name = "credit_limit", precision = 15, scale = 2)
    private BigDecimal creditLimit;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "wallet_id", nullable = false, updatable = false)
    @JsonIgnore
    private Wallet wallet;

    @OneToMany(mappedBy = "creditCard")
    @JsonIgnore
    private List<Transaction> transactions = new ArrayList<>();

    @JsonIgnore
    public Long getId() { return id; }
    public UUID getUuid() { return uuid; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Bank getBank() { return bank; }
    public void setBank(Bank bank) { this.bank = bank; }
    public Integer getPaymentDay() { return paymentDay; }
    public void setPaymentDay(Integer paymentDay) { this.paymentDay = paymentDay; }
    public Integer getClosingDaysBeforePayment() { return closingDaysBeforePayment; }
    public BigDecimal getCreditLimit() { return creditLimit; }
    public void setCreditLimit(BigDecimal creditLimit) { this.creditLimit = creditLimit; }

    public BigDecimal getUsedLimit() {
        return usedLimitExcluding(null);
    }

    public BigDecimal getAvailableLimit() {
        return creditLimit == null ? null : creditLimit.subtract(getUsedLimit());
    }

    public void changeCreditLimit(BigDecimal creditLimit) {
        BigDecimal validatedLimit = DomainValidation.money(creditLimit, "Credit limit");
        if (validatedLimit.compareTo(getUsedLimit()) < 0) {
            throw new IllegalArgumentException("Credit limit cannot be lower than the unpaid purchases total");
        }
        this.creditLimit = validatedLimit;
    }

    public void requireAvailableLimit(BigDecimal amount, Status status, UUID excludedTransactionUuid) {
        Transaction existing = transactions.stream().filter(t -> t.getUuid().equals(excludedTransactionUuid))
                .findFirst().orElse(null);
        if (existing != null && amount.compareTo(existing.getAmount()) <= 0) return;
        if (creditLimit == null) {
            throw new IllegalArgumentException("Configure the credit card limit before adding unpaid purchases");
        }
        BigDecimal available = creditLimit.subtract(usedLimitExcluding(excludedTransactionUuid));
        if (amount.compareTo(available) > 0) {
            throw new IllegalArgumentException("Insufficient credit card limit: available " + available
                    + ", requested " + amount);
        }
    }

    private BigDecimal usedLimitExcluding(UUID excludedTransactionUuid) {
        return transactions.stream()
                .filter(t -> t.getCreditCardInvoice() == null
                        || t.getCreditCardInvoice().getStatus() != InvoiceStatus.PAID)
                .filter(t -> !t.getUuid().equals(excludedTransactionUuid))
                .map(Transaction::getAmount)
                .reduce(new BigDecimal("0.00"), BigDecimal::add);
    }
    public Wallet getWallet() { return wallet; }
    public void setWallet(Wallet wallet) {
        if (this.wallet != null && this.wallet != wallet) {
            this.wallet.getCreditCards().remove(this);
        }
        this.wallet = wallet;
        if (wallet != null && !wallet.getCreditCards().contains(this)) {
            wallet.getCreditCards().add(this);
        }
    }
    public List<Transaction> getTransactions() { return transactions; }

    public void validate() {
        DomainValidation.text(name, "Credit card name", 255);
        DomainValidation.required(bank, "Bank");
        DomainValidation.required(wallet, "Wallet");
        DomainValidation.required(paymentDay, "Payment day");
        if (paymentDay < 1 || paymentDay > 31) {
            throw new IllegalArgumentException("Payment day must be between 1 and 31");
        }
        creditLimit = DomainValidation.money(creditLimit, "Credit limit");
    }

    public void revise(String name, Bank bank, Integer paymentDay, BigDecimal creditLimit, boolean hasLinkedRecords) {
        DomainValidation.text(name, "Credit card name", 255);
        DomainValidation.required(bank, "Bank");
        DomainValidation.required(paymentDay, "Payment day");
        if (paymentDay < 1 || paymentDay > 31) {
            throw new IllegalArgumentException("Payment day must be between 1 and 31");
        }
        if (hasLinkedRecords && this.bank != bank) {
            throw new IllegalStateException("Credit card bank cannot be changed while expenses or recurring transactions are linked");
        }
        if (hasLinkedRecords && !this.paymentDay.equals(paymentDay)) {
            throw new IllegalStateException("Payment day cannot change while purchases or recurring transactions are linked");
        }
        changeCreditLimit(creditLimit);
        this.name = name;
        this.bank = bank;
        this.paymentDay = paymentDay;
    }

    public List<LocalDate> installmentDates(LocalDate purchaseDate, int installments) {
        DomainValidation.required(purchaseDate, "Date");
        if (installments < 1 || installments > 120) {
            throw new IllegalArgumentException("Installments must be between 1 and 120");
        }
        YearMonth firstPaymentMonth = YearMonth.from(paymentDateForPurchase(purchaseDate));
        List<LocalDate> dates = new ArrayList<>(installments);
        dates.add(purchaseDate);
        for (int i = 1; i < installments; i++) {
            YearMonth targetPaymentMonth = firstPaymentMonth.plusMonths(i);
            LocalDate closing = closingDate(targetPaymentMonth);
            LocalDate periodStart = closingDate(targetPaymentMonth.minusMonths(1)).plusDays(1);
            LocalDate candidate = purchaseDate.plusMonths(i);
            if (candidate.isBefore(periodStart)) {
                candidate = periodStart;
            } else if (candidate.isAfter(closing)) {
                candidate = closing;
            }
            dates.add(candidate);
        }
        return dates;
    }

    public static List<BigDecimal> splitAmount(BigDecimal totalAmount, int installments) {
        BigDecimal validatedTotal = DomainValidation.money(totalAmount, "Amount");
        if (installments < 1 || installments > 120) {
            throw new IllegalArgumentException("Installments must be between 1 and 120");
        }
        long totalCents = validatedTotal.movePointRight(2).longValueExact();
        if (totalCents < installments) {
            throw new IllegalArgumentException("Amount is too small to split into " + installments + " installments");
        }
        long baseCents = totalCents / installments;
        long remainder = totalCents % installments;
        List<BigDecimal> parts = new ArrayList<>(installments);
        for (int i = 0; i < installments; i++) {
            long cents = baseCents + (i < remainder ? 1 : 0);
            parts.add(BigDecimal.valueOf(cents, 2));
        }
        return parts;
    }

    public LocalDate paymentDate(YearMonth paymentMonth) {
        if (paymentMonth.getYear() < 1 || paymentMonth.getYear() > 9999) {
            throw new IllegalArgumentException("Credit card payment date must be within years 1 to 9999");
        }
        return paymentMonth.atDay(Math.min(paymentDay, paymentMonth.lengthOfMonth()));
    }

    public LocalDate closingDate(YearMonth paymentMonth) {
        return paymentDate(paymentMonth).minusDays(closingDaysBeforePayment);
    }

    public LocalDate paymentDateForPurchase(LocalDate purchaseDate) {
        YearMonth paymentMonth = YearMonth.from(purchaseDate);
        while (purchaseDate.isAfter(closingDate(paymentMonth))) {
            paymentMonth = paymentMonth.plusMonths(1);
        }
        return paymentDate(paymentMonth);
    }

    public CreditCardInvoice invoice(YearMonth paymentMonth, List<Transaction> purchases) {
        if (paymentMonth.getYear() < 1 || paymentMonth.getYear() > 9999
                || paymentMonth.equals(YearMonth.of(1, 1))) {
            throw new IllegalArgumentException("Payment month must follow a supported purchase month");
        }
        LocalDate closingDate = closingDate(paymentMonth);
        LocalDate periodStart = closingDate(paymentMonth.minusMonths(1)).plusDays(1);
        if (periodStart.getYear() < 1) {
            periodStart = LocalDate.of(1, 1, 1);
        }
        final LocalDate start = periodStart;
        List<Transaction> items = purchases.stream()
                .filter(t -> t.getCreditCard() != null && uuid.equals(t.getCreditCard().getUuid()))
                .filter(t -> !t.getDate().isBefore(start) && !t.getDate().isAfter(closingDate))
                .toList();
        return new CreditCardInvoice(uuid, name, bank, periodStart, closingDate,
                paymentDate(paymentMonth), items);
    }
}
