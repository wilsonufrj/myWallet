package br.project.mywallet.domain.model;

import java.util.ArrayList;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.UUID;
import jakarta.persistence.*;

import java.util.List;


/**
 * @author wilsonramos
 */
@Entity
@Table(name = "wallet")
public class Wallet {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @Column(name = "name",
            nullable = false)
    private String name;


    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    @JsonIgnore
    private User owner;

    public User getOwner() { return owner; }

    public void setOwner(User owner) {
        if (this.owner != null && this.owner != owner) {
            throw new IllegalArgumentException("Wallet owner cannot be changed");
        }
        this.owner = owner;
    }

    @OneToMany(mappedBy = "wallet")
    private List<Month> months = new ArrayList<>();

    @OneToMany(mappedBy = "wallet", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("year ASC")
    @JsonIgnore
    private List<WalletYear> years = new ArrayList<>();

    @JsonIgnore
    public List<WalletYear> getYears() { return years; }

    public WalletYear addYear(Integer value) {
        if (years.stream().anyMatch(year -> year.getYear().equals(value))) {
            throw new IllegalStateException("A year already exists for this wallet");
        }
        WalletYear year = new WalletYear(this, value);
        years.add(year);
        return year;
    }

    public void initializeProjection(int creationYear) {
        if (creationYear < 1 || creationYear > 9998) {
            throw new IllegalArgumentException("Creation year must allow two projection years");
        }
        for (int value = creationYear; value <= creationYear + 1; value++) {
            addYear(value).fillMonths();
        }
    }

    @OneToMany(mappedBy = "wallet", cascade = CascadeType.ALL, orphanRemoval = true)
    @JsonIgnore
    private List<RecurringTransaction> recurringTransactions = new ArrayList<>();

    @JsonIgnore
    public List<RecurringTransaction> getRecurringTransactions() { return recurringTransactions; }

    @OneToMany(mappedBy = "wallet")
    @JsonIgnore
    private List<CreditCard> creditCards = new ArrayList<>();

    @JsonIgnore
    public List<CreditCard> getCreditCards() { return creditCards; }

    public Wallet() {
    }

    public Wallet(Long id, String name, List<Month> months) {
        this.id = id;
        this.name = name;
        this.months = months;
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

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public List<Month> getMonths() {
        return months;
    }

    public void setMonths(List<Month> months) {
        this.months = months;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append("Wallet{");
        sb.append("id=").append(id);
        sb.append(", name=").append(name);
        sb.append(", months=").append(months);
        sb.append('}');
        return sb.toString();
    }


    public void validate() {
        DomainValidation.required(name, "Wallet name");
        DomainValidation.required(owner, "Wallet owner");
    }
}
