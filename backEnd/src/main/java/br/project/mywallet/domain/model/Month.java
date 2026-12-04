package br.project.mywallet.domain.model;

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
    
    @OneToMany(
            mappedBy = "month",
            cascade = CascadeType.ALL,
            orphanRemoval = true
    )
    private List<Transaction> transactions;
    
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
    
    
    public void validate() {
        DomainValidation.required(name, "Month name");
        DomainValidation.required(year, "Year");
        DomainValidation.required(wallet, "Wallet");
    }
}
