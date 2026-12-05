package br.project.mywallet.domain.model;

import java.text.Normalizer;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.UUID;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.util.List;

/**
 *
 * @author wilsonramos
 */
@Entity
@Table(name = "month")
public class Month {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY) 
    private Long id;

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();
    
    @Column(name = "name")
    private String name;
    
    @Column(name = "year")
    private Integer year;
    
    @ManyToOne
    @JoinColumn(name = "wallet_id", nullable = false)
    private Wallet wallet;
    
    @ManyToOne(fetch = jakarta.persistence.FetchType.LAZY, optional = false)
    @JoinColumn(name = "wallet_year_id", nullable = false)
    @JsonIgnore
    private WalletYear walletYear;

    @JsonIgnore
    public WalletYear getWalletYear() { return walletYear; }

    public void setWalletYear(WalletYear walletYear) {
        if (walletYear != null && (!walletYear.getYear().equals(year)
                || wallet == null || !walletYear.getWallet().getUuid().equals(wallet.getUuid()))) {
            throw new IllegalArgumentException("Month must belong to the same wallet and year");
        }
        this.walletYear = walletYear;
    }

    @OneToMany(
            mappedBy = "month",
            cascade = CascadeType.ALL,
            orphanRemoval = true
    )
    private List<Transaction> transactions = new ArrayList<>();
    
    @OneToMany(mappedBy = "month", cascade = CascadeType.ALL, orphanRemoval = true)
    @JsonIgnore
    private List<RecurringOccurrence> recurringOccurrences = new ArrayList<>();

    @JsonIgnore
    public List<RecurringOccurrence> getRecurringOccurrences() { return recurringOccurrences; }

    public Month(){
        
    }

    public Month(String name, Integer year,Wallet wallet, List<Transaction> transactions) {
        this.name = name;
        this.year = year;
        this.wallet = wallet;
        this.transactions = transactions;
    }

    public Month(Long id, String name, Integer year, Wallet wallet, List<Transaction> transactions) {
        this.id = id;
        this.name = name;
        this.year = year;
        this.wallet = wallet;
        this.transactions = transactions;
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

    public Wallet getWallet() {
        return wallet;
    }

    public void setWallet(Wallet wallet) {
        this.wallet = wallet;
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

    public List<Transaction> getTransactions() {
        return transactions;
    }

    public void setTransactions(List<Transaction> transactions) {
        this.transactions = transactions;
    }
    
    
    public static String normalizeName(String name) {
        DomainValidation.required(name, "Month name");
        String normalized = Normalizer.normalize(name.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toUpperCase(Locale.ROOT);
        String[] portuguese = {"JANEIRO", "FEVEREIRO", "MARCO", "ABRIL", "MAIO", "JUNHO",
                "JULHO", "AGOSTO", "SETEMBRO", "OUTUBRO", "NOVEMBRO", "DEZEMBRO"};
        for (int i = 0; i < portuguese.length; i++) {
            if (portuguese[i].equals(normalized)) {
                return java.time.Month.of(i + 1).name();
            }
        }
        try {
            return java.time.Month.valueOf(normalized).name();
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Month name must be a full calendar month in English or Portuguese");
        }
    }

    public YearMonth period() {
        return YearMonth.of(year, java.time.Month.valueOf(normalizeName(name)));
    }

    public void requireEmptyForPeriodChange(String name, Integer year, Wallet wallet, boolean hasOccurrences) {
        boolean changed = !normalizeName(this.name).equals(normalizeName(name))
                || !Objects.equals(this.year, year) || !this.wallet.getUuid().equals(wallet.getUuid());
        if (changed && (hasOccurrences || (transactions != null && !transactions.isEmpty()))) {
            throw new IllegalStateException(
                    "A month with transactions or recurring occurrences cannot change period or wallet");
        }
    }

    public void validate() {
        name = normalizeName(name);
        DomainValidation.required(year, "Year");
        if (year < 1 || year > 9999) {
            throw new IllegalArgumentException("Year must be between 1 and 9999");
        }
        DomainValidation.required(wallet, "Wallet");
    }
}
