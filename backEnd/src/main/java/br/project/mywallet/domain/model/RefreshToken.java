package br.project.mywallet.domain.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "refresh_tokens")
public class RefreshToken {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;
    @Column(name = "token_hash", nullable = false, unique = true, length = 64, updatable = false)
    private String tokenHash;
    @Column(name = "family_uuid", nullable = false, updatable = false)
    private UUID familyUuid;
    @Column(name = "issued_at", nullable = false, updatable = false)
    private Instant issuedAt;
    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;
    @Column(name = "revoked_at")
    private Instant revokedAt;

    protected RefreshToken() { }

    public RefreshToken(User user, String tokenHash, UUID familyUuid, Instant issuedAt, Instant expiresAt) {
        DomainValidation.required(user, "User");
        DomainValidation.required(tokenHash, "Token hash");
        DomainValidation.required(familyUuid, "Token family");
        DomainValidation.required(issuedAt, "Issue date");
        DomainValidation.required(expiresAt, "Expiry date");
        if (!expiresAt.isAfter(issuedAt)) throw new IllegalArgumentException("Invalid refresh token expiry");
        this.user = user;
        this.tokenHash = tokenHash;
        this.familyUuid = familyUuid;
        this.issuedAt = issuedAt;
        this.expiresAt = expiresAt;
    }

    @JsonIgnore public Long getId() { return id; }
    public UUID getUuid() { return uuid; }
    @JsonIgnore public User getUser() { return user; }
    @JsonIgnore public String getTokenHash() { return tokenHash; }
    public UUID getFamilyUuid() { return familyUuid; }
    public Instant getIssuedAt() { return issuedAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getRevokedAt() { return revokedAt; }
    public boolean isUsableAt(Instant now) { return revokedAt == null && expiresAt.isAfter(now); }
    public void revoke(Instant now) { if (revokedAt == null) revokedAt = now; }
}
