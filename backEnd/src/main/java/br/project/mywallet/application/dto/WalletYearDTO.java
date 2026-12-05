package br.project.mywallet.application.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.UUID;

public class WalletYearDTO {
    private UUID uuid;
    private Integer year;
    private WalletDTO wallet;
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private List<MonthDTO> months;

    public UUID getUuid() { return uuid; }
    public void setUuid(UUID uuid) { this.uuid = uuid; }
    public Integer getYear() { return year; }
    public void setYear(Integer year) { this.year = year; }
    public WalletDTO getWallet() { return wallet; }
    public void setWallet(WalletDTO wallet) { this.wallet = wallet; }
    public List<MonthDTO> getMonths() { return months; }
    public void setMonths(List<MonthDTO> months) { this.months = months; }
}
