package br.project.mywallet.application.auth.usecase;

import br.project.mywallet.application.auth.*;
import br.project.mywallet.application.dto.*;
import br.project.mywallet.domain.model.*;
import br.project.mywallet.infrastructure.persistence.*;
import br.project.mywallet.presentation.exception.*;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthUseCase {
    private final CredentialsAuthenticator credentials;
    private final AccessTokenIssuer issuer;
    private final RefreshTokens tokens;
    private final IUserRepository users;
    private final IRefreshTokenRepository refreshTokens;
    private final Clock clock;

    public AuthUseCase(CredentialsAuthenticator credentials, AccessTokenIssuer issuer, RefreshTokens tokens,
            IUserRepository users, IRefreshTokenRepository refreshTokens, Clock clock) {
        this.credentials = credentials;
        this.issuer = issuer;
        this.tokens = tokens;
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.clock = clock;
    }

    @Transactional
    public SessionTokens login(LoginRequest request) {
        if (request.username() == null || request.username().isBlank() || request.password() == null)
            throw new AuthenticationRequiredException("Invalid credentials");
        UUID uuid = credentials.authenticate(User.normalizeUsername(request.username()), request.password());
        User user = users.findByUuid(uuid).orElseThrow(() -> new AuthenticationRequiredException("Invalid credentials"));
        return createSession(user, UUID.randomUUID(), clock.instant().plus(tokens.lifetime()));
    }

    @Transactional(noRollbackFor = InvalidRefreshTokenException.class)
    public SessionTokens refresh(String value) {
        if (value == null || value.isBlank()) throw invalidRefresh();
        String hash = tokens.hash(value);
        // Serialize rotation and family revocation for this user before loading any token state.
        users.lockRefreshOwner(hash).orElseThrow(this::invalidRefresh);
        RefreshToken current = refreshTokens.findByTokenHash(hash).orElseThrow(this::invalidRefresh);
        if (!current.isUsableAt(clock.instant())) {
            refreshTokens.revokeFamily(current.getFamilyUuid(), clock.instant());
            throw invalidRefresh();
        }
        current.revoke(clock.instant());
        return createSession(current.getUser(), current.getFamilyUuid(), current.getExpiresAt());
    }

    @Transactional
    public void logout(String value) {
        if (value == null || value.isBlank()) return;
        String hash = tokens.hash(value);
        if (users.lockRefreshOwner(hash).isEmpty()) return;
        refreshTokens.findByTokenHash(hash).ifPresent(token ->
                refreshTokens.revokeFamily(token.getFamilyUuid(), clock.instant()));
    }

    private SessionTokens createSession(User user, UUID family, java.time.Instant expiresAt) {
        String raw = tokens.generate();
        refreshTokens.save(new RefreshToken(user, tokens.hash(raw), family, clock.instant(), expiresAt));
        return new SessionTokens(issuer.issue(user.getUuid()), raw, expiresAt);
    }

    private InvalidRefreshTokenException invalidRefresh() {
        return new InvalidRefreshTokenException("Invalid refresh token");
    }
}
