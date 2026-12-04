package br.project.mywallet.domain.model;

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

    @Column(name = "amount")
    private Float amount;

    @Column(name = "installments")
    private Integer installments;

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

    @Enumerated(EnumType.STRING)
    @Column(name = "transaction_type", nullable = false)
    private TransactionType transactionType;

    public Transaction() {
    }

    public Transaction(Long id, LocalDate date, String description, Float amount, Integer installments, Boolean income, Bank bank, PaymentMethod paymentMethod, Status status, String responsiblePerson, Month month, TransactionType transactionType) {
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

    public Float getAmount() {
        return amount;
    }

    public void setAmount(Float amount) {
        this.amount = amount;
    }

    public Integer getInstallments() {
        return installments;
    }

    public void setInstallments(Integer installments) {
        this.installments = installments;
    }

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
    public void validate() {
        DomainValidation.required(date, "Date");
        DomainValidation.required(description, "Description");
        DomainValidation.required(amount, "Amount");
        DomainValidation.required(installments, "Installments");
        DomainValidation.required(income, "Income");
        DomainValidation.required(bank, "Bank");
        DomainValidation.required(paymentMethod, "Payment method");
        DomainValidation.required(status, "Status");
        DomainValidation.required(responsiblePerson, "Responsible person");
        DomainValidation.required(month, "Month");
        DomainValidation.required(transactionType, "Transaction type");
    }
}
