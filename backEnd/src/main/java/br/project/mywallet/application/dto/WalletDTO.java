package br.project.mywallet.application.dto;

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
