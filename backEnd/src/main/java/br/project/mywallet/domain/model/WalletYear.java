package br.project.mywallet.domain.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "wallet_year", uniqueConstraints =
        @UniqueConstraint(name = "uk_wallet_year_period", columnNames = {"wallet_id", "year"}))
public class WalletYear {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @Column(nullable = false, updatable = false)
    private Integer year;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "wallet_id", nullable = false, updatable = false)
    @JsonIgnore
    private Wallet wallet;

    @OneToMany(mappedBy = "walletYear", cascade = CascadeType.ALL)
    private List<Month> months = new ArrayList<>();

    protected WalletYear() { }

    public WalletYear(Wallet wallet, Integer year) {
        this.wallet = wallet;
        this.year = year;
        validate();
    }

    @JsonIgnore
    public Long getId() { return id; }
    public UUID getUuid() { return uuid; }
    public Integer getYear() { return year; }
    public Wallet getWallet() { return wallet; }
    public List<Month> getMonths() { return months; }

    public void validate() {
        DomainValidation.required(wallet, "Wallet");
        validateYear(year);
    }

    public static void validateYear(Integer year) {
        DomainValidation.required(year, "Year");
        if (year < 1 || year > 9999) {
            throw new IllegalArgumentException("Year must be between 1 and 9999");
        }
    }

    public void addMonth(Month month) {
        if (!wallet.getUuid().equals(month.getWallet().getUuid()) || !year.equals(month.getYear())) {
            throw new IllegalArgumentException("Month must belong to the same wallet and year");
        }
        if (months.stream().anyMatch(existing -> existing != month
                && Month.normalizeName(existing.getName()).equals(Month.normalizeName(month.getName())))) {
            throw new IllegalStateException("A month already exists for this year");
        }
        month.setWalletYear(this);
        if (!months.contains(month)) months.add(month);
        if (!wallet.getMonths().contains(month)) wallet.getMonths().add(month);
    }

    public void fillMonths() {
        for (java.time.Month calendarMonth : java.time.Month.values()) {
            if (months.stream().noneMatch(month -> Month.normalizeName(month.getName()).equals(calendarMonth.name()))) {
                addMonth(new Month(calendarMonth.name(), year, wallet, new ArrayList<>()));
            }
        }
        months.sort(java.util.Comparator.comparing(Month::period));
    }
}
