package br.project.mywallet.domain.model;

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

    @OneToMany(mappedBy = "wallet",
            cascade = CascadeType.ALL,
            orphanRemoval = true)
    private List<Month> months;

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
