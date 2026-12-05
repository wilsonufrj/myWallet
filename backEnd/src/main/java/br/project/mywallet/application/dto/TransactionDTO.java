package br.project.mywallet.application.dto;

import java.math.BigDecimal;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.UUID;
import java.time.LocalDate;
import br.project.mywallet.domain.enums.*;

/**
 *
 * @author wilsonramos
 */
public class TransactionDTO {
    private UUID uuid;

    private LocalDate date;

    private String description;

    private BigDecimal amount;

    private Integer installments;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Integer installmentNumber;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private UUID installmentGroupUuid;

    private Bank bank;

    private PaymentMethod paymentMethod;

    private Status status;

    private String responsiblePerson;

    private MonthDTO month;

    private TransactionType transactionType;

    private Boolean income;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private UUID creditCardInvoiceUuid;
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private InvoiceStatus creditCardInvoiceStatus;
    public InvoiceStatus getCreditCardInvoiceStatus() { return creditCardInvoiceStatus; }
    public void setCreditCardInvoiceStatus(InvoiceStatus status) { creditCardInvoiceStatus = status; }
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private boolean invoicePayment;
    public UUID getCreditCardInvoiceUuid() { return creditCardInvoiceUuid; }
    public void setCreditCardInvoiceUuid(UUID uuid) { creditCardInvoiceUuid = uuid; }
    public boolean isInvoicePayment() { return invoicePayment; }
    public void setInvoicePayment(boolean value) { invoicePayment = value; }

    private UUID creditCardUuid;

    public UUID getCreditCardUuid() { return creditCardUuid; }
    public void setCreditCardUuid(UUID creditCardUuid) { this.creditCardUuid = creditCardUuid; }

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private UUID recurringTransactionUuid;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private RecurringCategory recurringCategory;

    public UUID getRecurringTransactionUuid() { return recurringTransactionUuid; }
    public void setRecurringTransactionUuid(UUID recurringTransactionUuid) { this.recurringTransactionUuid = recurringTransactionUuid; }
    public RecurringCategory getRecurringCategory() { return recurringCategory; }
    public void setRecurringCategory(RecurringCategory recurringCategory) { this.recurringCategory = recurringCategory; }

    public TransactionDTO(){}

    public TransactionDTO(UUID uuid, LocalDate date, String description, BigDecimal amount, Integer installments, Bank bank, PaymentMethod paymentMethod, Status status, String responsiblePerson, MonthDTO month, TransactionType transactionType, Boolean income) {
        this.uuid = uuid;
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

    public UUID getUuid() {
        return uuid;
    }

    public void setUuid(UUID uuid) {
        this.uuid = uuid;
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
        this.installmentGroupUuid = installmentGroupUuid;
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

    public MonthDTO getMonth() {
        return month;
    }

    public void setMonth(MonthDTO month) {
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
}
