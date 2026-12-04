package br.project.mywallet.infrastructure.security;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.io.Resource;

@ConfigurationProperties(prefix = "security.auth")
public record AuthProperties(String issuer, String audience, Resource privateKey, Resource publicKey,
        Duration accessTtl, Duration refreshTtl, boolean secureCookies, List<String> allowedOrigins) {
    public AuthProperties {
        if (issuer == null || issuer.isBlank() || audience == null || audience.isBlank())
            throw new IllegalArgumentException("JWT issuer and audience are required");
        if (accessTtl == null || accessTtl.isZero() || accessTtl.isNegative()
                || refreshTtl == null || refreshTtl.isZero() || refreshTtl.isNegative())
            throw new IllegalArgumentException("Token lifetimes must be positive");
        if (allowedOrigins == null || allowedOrigins.isEmpty() || allowedOrigins.contains("*"))
            throw new IllegalArgumentException("Explicit CORS origins are required");
    }
}
