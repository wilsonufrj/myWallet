package br.project.mywallet.application.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.UUID;
import java.util.List;

/**
 *
 * @author wilsonramos
 */
public class WalletDTO {

    private UUID uuid;

    private String name;

    private List<MonthDTO> months;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private List<WalletYearDTO> years;

    public List<WalletYearDTO> getYears() { return years; }
    public void setYears(List<WalletYearDTO> years) { this.years = years; }

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private List<CreditCardDTO> creditCards;

    public List<CreditCardDTO> getCreditCards() { return creditCards; }

    public void setCreditCards(List<CreditCardDTO> creditCards) { this.creditCards = creditCards; }

    public WalletDTO() {
    }

    public WalletDTO(UUID uuid, String name, List<MonthDTO> months) {
        this.uuid = uuid;
        this.name = name;
        this.months = months;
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

    public List<MonthDTO> getMonths() {
        return months;
    }

    public void setMonths(List<MonthDTO> months) {
        this.months = months;
    }

}
