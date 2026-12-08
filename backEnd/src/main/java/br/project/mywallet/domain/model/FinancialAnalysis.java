package br.project.mywallet.domain.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "financial_analysis")
public class FinancialAnalysis {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "month_id")
    private Month month;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "wallet_year_id")
    private WalletYear walletYear;
    @Column(name = "source_fingerprint", nullable = false, length = 64)
    private String sourceFingerprint;
    @Column(name = "generated_at", nullable = false)
    private Instant generatedAt;
    @Column(name = "content", nullable = false, columnDefinition = "text")
    private String content;

    protected FinancialAnalysis() { }
    @JsonIgnore public Long getId() { return id; }
    public UUID getUuid() { return uuid; }
    public String getSourceFingerprint() { return sourceFingerprint; }
    public Instant getGeneratedAt() { return generatedAt; }
    public String getContent() { return content; }
}
