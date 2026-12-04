package br.project.mywallet.infrastructure.security;

import br.project.mywallet.infrastructure.config.SecurityConfig;
import java.nio.charset.StandardCharsets;
import java.security.KeyPairGenerator;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import static org.junit.jupiter.api.Assertions.*;

class SecurityConfigTest {
    @Test
    void developmentSigningKey_WhenLocationsAreEmpty_ShouldSignTokensWithoutFiles() throws Exception {
        var props = new AuthProperties("mywallet", "mywallet-api", null, null,
                Duration.ofMinutes(15), Duration.ofDays(7), false, List.of("http://localhost:3000"));
        var config = new SecurityConfig();
        var key = config.developmentSigningKey(props);
        assertTrue(key.toRSAPublicKey().getModulus().bitLength() >= 2048);
        var clock = Clock.systemUTC();
        var token = new JwtTokenIssuer(config.jwtEncoder(key), props, clock).issue(UUID.randomUUID());
        assertDoesNotThrow(() -> config.jwtDecoder(key, props, clock).decode(token.accessToken()));
        assertNotEquals(key.getModulus(), config.developmentSigningKey(props).getModulus());
    }

    @Test
    void developmentSigningKey_WhenLocationsAreConfigured_ShouldUseAndValidateThem() throws Exception {
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        var pair = generator.generateKeyPair();
        var props = properties(pair);
        var config = new SecurityConfig();
        assertEquals(pair.getPublic(), config.developmentSigningKey(props).toRSAPublicKey());
        var incomplete = new AuthProperties(props.issuer(), props.audience(), props.privateKey(), null,
                props.accessTtl(), props.refreshTtl(), false, props.allowedOrigins());
        assertThrows(IllegalArgumentException.class, () -> config.developmentSigningKey(incomplete));
    }

    private ByteArrayResource pem(String type, byte[] value) {
        String text = "-----BEGIN " + type + "-----\n" + Base64.getMimeEncoder().encodeToString(value)
                + "\n-----END " + type + "-----\n";
        return new ByteArrayResource(text.getBytes(StandardCharsets.US_ASCII));
    }
    private AuthProperties properties(java.security.KeyPair pair) {
        return new AuthProperties("mywallet", "mywallet-api", pem("PRIVATE KEY", pair.getPrivate().getEncoded()),
                pem("PUBLIC KEY", pair.getPublic().getEncoded()), Duration.ofMinutes(15), Duration.ofDays(7), true,
                List.of("https://wallet.example.com"));
    }

    @Test
    void signingKey_ShouldRejectMissingInvalidWeakOrMismatchedKeys() throws Exception {
        var config = new SecurityConfig();
        var absent = new AuthProperties("issuer", "audience", null, null, Duration.ofMinutes(15), Duration.ofDays(7), true, List.of("https://wallet.example.com"));
        assertThrows(IllegalArgumentException.class, () -> config.signingKey(absent));
        var malformed = new AuthProperties("issuer", "audience", new ByteArrayResource(new byte[]{1}),
                new ByteArrayResource(new byte[]{1}), Duration.ofMinutes(15), Duration.ofDays(7), true, List.of("https://wallet.example.com"));
        assertThrows(Exception.class, () -> config.signingKey(malformed));
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(1024);
        assertThrows(IllegalArgumentException.class, () -> config.signingKey(properties(generator.generateKeyPair())));
        generator.initialize(2048);
        var first = properties(generator.generateKeyPair()); var second = properties(generator.generateKeyPair());
        var mismatched = new AuthProperties(first.issuer(), first.audience(), first.privateKey(), second.publicKey(),
                first.accessTtl(), first.refreshTtl(), true, first.allowedOrigins());
        assertThrows(IllegalArgumentException.class, () -> config.signingKey(mismatched));
    }

    @Test
    void jwt_ShouldValidateRequiredClaimsAndClockSkewWithoutThrowingUnexpectedErrors() throws Exception {
        var generator = KeyPairGenerator.getInstance("RSA"); generator.initialize(2048);
        var props = properties(generator.generateKeyPair()); var config = new SecurityConfig();
        var key = config.signingKey(props); var encoder = config.jwtEncoder(key);
        Instant now = Instant.parse("2026-12-03T12:00:00Z"); Clock clock = Clock.fixed(now, ZoneOffset.UTC);
        var decoder = config.jwtDecoder(key, props, clock);
        String subject = UUID.randomUUID().toString();
        for (String missing : List.of("aud", "sub", "iat", "nbf", "exp", "jti")) {
            var claims = new HashMap<String,Object>(Map.of("iss",props.issuer(),"aud",List.of(props.audience()),
                    "sub",subject,"iat",now,"nbf",now,"exp",now.plusSeconds(900),"jti",UUID.randomUUID().toString()));
            claims.remove(missing);
            String encoded = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(),
                    JwtClaimsSet.builder().claims(values -> values.putAll(claims)).build())).getTokenValue();
            assertThrows(JwtException.class, () -> decoder.decode(encoded), missing);
        }
        for (long future : new long[]{31, 90}) {
            var claims = JwtClaimsSet.builder().issuer(props.issuer()).audience(List.of(props.audience()))
                    .subject(subject).issuedAt(now.plusSeconds(future)).notBefore(now).expiresAt(now.plusSeconds(900))
                    .id(UUID.randomUUID().toString()).build();
            String encoded = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(), claims)).getTokenValue();
            assertThrows(JwtException.class, () -> decoder.decode(encoded));
        }
        var futureNotBefore = JwtClaimsSet.builder().issuer(props.issuer()).audience(List.of(props.audience()))
                .subject(subject).issuedAt(now).notBefore(now.plusSeconds(90)).expiresAt(now.plusSeconds(900))
                .id(UUID.randomUUID().toString()).build();
        String futureToken = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(), futureNotBefore)).getTokenValue();
        assertThrows(JwtException.class, () -> decoder.decode(futureToken));
        var claims = JwtClaimsSet.builder().issuer(props.issuer()).audience(List.of(props.audience()))
                .subject(subject).issuedAt(now).notBefore(now).expiresAt(now.plusSeconds(900)).id(UUID.randomUUID().toString()).build();
        String wrongAlgorithm = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS512).build(), claims)).getTokenValue();
        assertThrows(JwtException.class, () -> decoder.decode(wrongAlgorithm));
        var response = new JwtTokenIssuer(encoder, props, clock).issue(UUID.fromString(subject));
        assertEquals(subject, decoder.decode(response.accessToken()).getSubject());
        assertEquals(now.plusSeconds(900), decoder.decode(response.accessToken()).getExpiresAt());
        var issuer = new JwtTokenIssuer(encoder, props, Clock.offset(clock, Duration.ofSeconds(-910)));
        assertDoesNotThrow(() -> decoder.decode(issuer.issue(UUID.fromString(subject)).accessToken()));
        var expired = new JwtTokenIssuer(encoder, props, Clock.offset(clock, Duration.ofSeconds(-940)));
        assertThrows(JwtException.class, () -> decoder.decode(expired.issue(UUID.fromString(subject)).accessToken()));
    }
}
