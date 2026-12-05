package br.project.mywallet.application.dto;

import java.util.UUID;
import java.util.List;

/**
 *
 * @author wilsonramos
 */
public class MonthDTO {
    private UUID uuid;

    private String name;

    private Integer year;

    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private UUID walletYearUuid;

    public UUID getWalletYearUuid() { return walletYearUuid; }
    public void setWalletYearUuid(UUID walletYearUuid) { this.walletYearUuid = walletYearUuid; }

    private WalletDTO wallet;

    private List<TransactionDTO> transactions;

    public MonthDTO(){}

    public MonthDTO(UUID uuid, String name, Integer year, WalletDTO wallet, List<TransactionDTO> transactions) {
        this.uuid = uuid;
        this.name = name;
        this.year = year;
        this.wallet = wallet;
        this.transactions = transactions;
    }

    public UUID getUuid() {
        return uuid;
    }

    public void setUuid(UUID uuid) {
        this.uuid = uuid;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Integer getYear() {
        return year;
    }

    public void setYear(Integer year) {
        this.year = year;
    }

    public WalletDTO getWallet() {
        return wallet;
    }

    public void setWallet(WalletDTO wallet) {
        this.wallet = wallet;
    }

    public List<TransactionDTO> getTransactions() {
        return transactions;
    }

    public void setTransactions(List<TransactionDTO> transactions) {
        this.transactions = transactions;
    }

}
