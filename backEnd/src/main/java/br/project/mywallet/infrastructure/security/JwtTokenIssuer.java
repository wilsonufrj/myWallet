package br.project.mywallet.infrastructure.security;

import br.project.mywallet.application.auth.AccessTokenIssuer;
import br.project.mywallet.application.dto.AccessTokenResponse;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Component;

@Component
public class JwtTokenIssuer implements AccessTokenIssuer {
    private final JwtEncoder encoder;
    private final AuthProperties properties;
    private final Clock clock;

    public JwtTokenIssuer(JwtEncoder encoder, AuthProperties properties, Clock clock) {
        this.encoder = encoder;
        this.properties = properties;
        this.clock = clock;
    }

    public AccessTokenResponse issue(UUID userUuid) {
        var now = clock.instant();
        var claims = JwtClaimsSet.builder().subject(userUuid.toString()).issuer(properties.issuer())
                .audience(List.of(properties.audience())).issuedAt(now).notBefore(now)
                .expiresAt(now.plus(properties.accessTtl())).id(UUID.randomUUID().toString()).build();
        String value = encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(SignatureAlgorithm.RS256).build(), claims)).getTokenValue();
        return new AccessTokenResponse(value, "Bearer", properties.accessTtl().toSeconds());
    }
}
