package br.project.mywallet.application.dto;

import java.util.UUID;
import java.math.BigDecimal;
import java.time.YearMonth;
import com.fasterxml.jackson.annotation.JsonProperty;
import br.project.mywallet.domain.enums.Bank;
import br.project.mywallet.domain.enums.RecurringCategory;
import br.project.mywallet.domain.enums.PaymentMethod;
import br.project.mywallet.domain.enums.TransactionType;

public class RecurringTransactionDTO {
    private UUID uuid;
    private WalletDTO wallet;
    private String description;
    private BigDecimal amount;
    private RecurringCategory category;
    private Integer dayOfMonth;
    private Bank bank;
    private PaymentMethod paymentMethod;
    private TransactionType transactionType;
    private String responsiblePerson;
    private UUID creditCardUuid;
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private YearMonth startMonth;
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private boolean income;

    public UUID getUuid() { return uuid; }
    public YearMonth getStartMonth() { return startMonth; }
    public void setStartMonth(YearMonth startMonth) { this.startMonth = startMonth; }
    public void setUuid(UUID uuid) { this.uuid = uuid; }
    public WalletDTO getWallet() { return wallet; }
    public void setWallet(WalletDTO wallet) { this.wallet = wallet; }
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
    public UUID getCreditCardUuid() { return creditCardUuid; }
    public void setCreditCardUuid(UUID creditCardUuid) { this.creditCardUuid = creditCardUuid; }
    public boolean getIncome() { return income; }
    public void setIncome(boolean income) { this.income = income; }
}
