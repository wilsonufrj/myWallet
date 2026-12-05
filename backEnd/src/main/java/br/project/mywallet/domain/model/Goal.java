package br.project.mywallet.domain.model;

import br.project.mywallet.domain.enums.GoalPeriod;
import br.project.mywallet.domain.enums.GoalStatus;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "goal")
public class Goal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @Column(name = "title", nullable = false)
    private String title;

    @Column(name = "description", length = 1000)
    private String description;

    @Column(name = "year", nullable = false)
    private Integer year;

    @Enumerated(EnumType.STRING)
    @Column(name = "period", nullable = false, length = 20)
    private GoalPeriod period;

    @Column(name = "target_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal targetAmount;

    @Column(name = "current_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal currentAmount = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private GoalStatus status = GoalStatus.NOT_STARTED;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    @JsonIgnore
    private User owner;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "wallet_id")
    private Wallet wallet;

    public Goal() {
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

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Integer getYear() {
        return year;
    }

    public void setYear(Integer year) {
        this.year = year;
    }

    public GoalPeriod getPeriod() {
        return period;
    }

    public void setPeriod(GoalPeriod period) {
        this.period = period;
    }

    public BigDecimal getTargetAmount() {
        return targetAmount;
    }

    public void setTargetAmount(BigDecimal targetAmount) {
        this.targetAmount = targetAmount;
    }

    public BigDecimal getCurrentAmount() {
        return currentAmount;
    }

    public void setCurrentAmount(BigDecimal currentAmount) {
        this.currentAmount = currentAmount;
    }

    public GoalStatus getStatus() {
        return status;
    }

    public void setStatus(GoalStatus status) {
        this.status = status;
    }

    public User getOwner() {
        return owner;
    }

    public void setOwner(User owner) {
        if (this.owner != null && this.owner != owner) {
            throw new IllegalArgumentException("Goal owner cannot be changed");
        }
        this.owner = owner;
    }

    public Wallet getWallet() {
        return wallet;
    }

    public void setWallet(Wallet wallet) {
        this.wallet = wallet;
    }

    public void validate() {
        DomainValidation.required(title, "Goal title");
        DomainValidation.required(year, "Goal year");
        DomainValidation.required(period, "Goal period");
        DomainValidation.required(targetAmount, "Goal targetAmount");
        DomainValidation.required(currentAmount, "Goal currentAmount");
        DomainValidation.required(status, "Goal status");
        DomainValidation.required(owner, "Goal owner");
        if (year < 2000 || year > 2100) {
            throw new IllegalArgumentException("Goal year must be between 2000 and 2100");
        }
        if (targetAmount.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Goal targetAmount must not be negative");
        }
        if (currentAmount.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Goal currentAmount must not be negative");
        }
        if (description != null && description.length() > 1000) {
            throw new IllegalArgumentException("Goal description must be at most 1000 characters");
        }
    }
}
