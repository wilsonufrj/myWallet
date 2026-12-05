package br.project.mywallet.application.dto;

import br.project.mywallet.domain.enums.Bank;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.UUID;
import java.math.BigDecimal;

public class CreditCardDTO {
    private UUID uuid;
    private String name;
    private Bank bank;
    private Integer paymentDay;
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Integer closingDaysBeforePayment;
    private BigDecimal creditLimit;
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private BigDecimal usedLimit;
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private BigDecimal availableLimit;
    private WalletDTO wallet;
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private List<TransactionDTO> transactions;

    public UUID getUuid() { return uuid; }
    public void setUuid(UUID uuid) { this.uuid = uuid; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Bank getBank() { return bank; }
    public void setBank(Bank bank) { this.bank = bank; }
    public Integer getPaymentDay() { return paymentDay; }
    public void setPaymentDay(Integer paymentDay) { this.paymentDay = paymentDay; }
    public BigDecimal getCreditLimit() { return creditLimit; }
    public void setCreditLimit(BigDecimal creditLimit) { this.creditLimit = creditLimit; }
    public BigDecimal getUsedLimit() { return usedLimit; }
    public void setUsedLimit(BigDecimal usedLimit) { this.usedLimit = usedLimit; }
    public BigDecimal getAvailableLimit() { return availableLimit; }
    public void setAvailableLimit(BigDecimal availableLimit) { this.availableLimit = availableLimit; }
    public Integer getClosingDaysBeforePayment() { return closingDaysBeforePayment; }
    public void setClosingDaysBeforePayment(Integer closingDaysBeforePayment) {
        this.closingDaysBeforePayment = closingDaysBeforePayment;
    }
    public WalletDTO getWallet() { return wallet; }
    public void setWallet(WalletDTO wallet) { this.wallet = wallet; }
    public List<TransactionDTO> getTransactions() { return transactions; }
    public void setTransactions(List<TransactionDTO> transactions) { this.transactions = transactions; }
}
