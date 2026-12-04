package br.project.mywallet.infrastructure.config;

import br.project.mywallet.domain.model.User;
import br.project.mywallet.infrastructure.persistence.IUserRepository;
import br.project.mywallet.infrastructure.security.*;
import com.nimbusds.jose.jwk.*;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import java.security.Signature;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.*;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.*;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.*;
import org.springframework.security.web.servlet.util.matcher.MvcRequestMatcher;
import org.springframework.web.servlet.handler.HandlerMappingIntrospector;
import org.springframework.web.cors.*;

@Configuration
@EnableConfigurationProperties(AuthProperties.class)
public class SecurityConfig {
    @Bean public Clock clock() { return Clock.systemUTC(); }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new DelegatingPasswordEncoder("bcrypt", Map.of("bcrypt", new BCryptPasswordEncoder(12)));
    }

    @Bean
    public AuthenticationManager authenticationManager(IUserRepository users, PasswordEncoder encoder) {
        UserDetailsService service = username -> {
            User user = users.findByUsername(User.normalizeUsername(username))
                    .orElseThrow(() -> new UsernameNotFoundException("Invalid credentials"));
            return org.springframework.security.core.userdetails.User.withUsername(user.getUuid().toString())
                    .password(user.getPasswordHash()).authorities("ROLE_USER").build();
        };
        var provider = new DaoAuthenticationProvider(encoder);
        provider.setUserDetailsService(service);
        return new ProviderManager(provider);
    }

    @Bean
    @Profile("dev & !prod")
    public RSAKey developmentSigningKey(AuthProperties properties) throws Exception {
        if (properties.privateKey() != null || properties.publicKey() != null) {
            return signingKey(properties);
        }
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        var pair = generator.generateKeyPair();
        return new RSAKey.Builder((RSAPublicKey) pair.getPublic())
                .privateKey((RSAPrivateKey) pair.getPrivate()).build();
    }

    @Bean
    @Profile("!dev | prod")
    public RSAKey signingKey(AuthProperties properties) throws Exception {
        if (properties.privateKey() == null || properties.publicKey() == null)
            throw new IllegalArgumentException("JWT_PRIVATE_KEY_LOCATION and JWT_PUBLIC_KEY_LOCATION are required");
        RSAPrivateKey privateKey;
        RSAPublicKey publicKey;
        try (var privateStream = properties.privateKey().getInputStream();
             var publicStream = properties.publicKey().getInputStream()) {
            privateKey = RsaKeyConverters.pkcs8().convert(privateStream);
            publicKey = RsaKeyConverters.x509().convert(publicStream);
        }
        if (privateKey == null || publicKey == null || publicKey.getModulus().bitLength() < 2048
                || !privateKey.getModulus().equals(publicKey.getModulus()))
            throw new IllegalArgumentException("A matching RSA key pair of at least 2048 bits is required");
        Signature signature = Signature.getInstance("SHA256withRSA");
        signature.initSign(privateKey);
        signature.update(new byte[]{1, 2, 3});
        byte[] proof = signature.sign();
        signature.initVerify(publicKey);
        signature.update(new byte[]{1, 2, 3});
        if (!signature.verify(proof)) throw new IllegalArgumentException("JWT key pair does not match");
        return new RSAKey.Builder(publicKey).privateKey(privateKey).build();
    }

    @Bean
    public JwtEncoder jwtEncoder(RSAKey key) {
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key)));
    }

    @Bean
    public JwtDecoder jwtDecoder(RSAKey key, AuthProperties properties, Clock clock) throws Exception {
        var decoder = NimbusJwtDecoder.withPublicKey(key.toRSAPublicKey()).build();
        var timestamps = new JwtTimestampValidator(Duration.ofSeconds(30));
        timestamps.setClock(clock);
        OAuth2TokenValidator<Jwt> claims = jwt -> {
            boolean valid = jwt.getExpiresAt() != null && jwt.getIssuedAt() != null && jwt.getNotBefore() != null
                    && jwt.getAudience() != null && jwt.getAudience().contains(properties.audience())
                    && jwt.getId() != null && !jwt.getId().isBlank()
                    && !jwt.getIssuedAt().isAfter(clock.instant().plusSeconds(30))
                    && jwt.getExpiresAt().isAfter(jwt.getIssuedAt());
            try { UUID.fromString(jwt.getSubject()); } catch (Exception ex) { valid = false; }
            return valid ? OAuth2TokenValidatorResult.success() : OAuth2TokenValidatorResult.failure(
                    new OAuth2Error("invalid_token", "Invalid token claims", null));
        };
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(timestamps,
                new JwtIssuerValidator(properties.issuer()), claims));
        return decoder;
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(AuthProperties properties) {
        var cors = new CorsConfiguration();
        cors.setAllowedOrigins(properties.allowedOrigins());
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-XSRF-TOKEN"));
        cors.setAllowCredentials(true);
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cors);
        return source;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, SecurityProblemWriter problems,
            AuthProperties properties, HandlerMappingIntrospector introspector) throws Exception {
        var authPosts = new MvcRequestMatcher(introspector, "/api/auth/**");
        authPosts.setMethod(HttpMethod.POST);
        var csrf = new CookieCsrfTokenRepository();
        csrf.setCookieHttpOnly(false);
        csrf.setCookiePath("/");
        csrf.setCookieCustomizer(cookie -> cookie.secure(properties.secureCookies()).sameSite("Lax"));
        http.cors(cors -> { })
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(cache -> cache.disable())
                .httpBasic(basic -> basic.disable()).formLogin(form -> form.disable()).logout(logout -> logout.disable())
                .csrf(config -> config.csrfTokenRepository(csrf)
                        .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler())
                        .requireCsrfProtectionMatcher(authPosts))
                .authorizeHttpRequests(auth -> auth.requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/csrf").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login", "/api/auth/refresh", "/api/auth/logout").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, ex) -> problems.write(response, HttpStatus.UNAUTHORIZED, "Authentication is required"))
                        .accessDeniedHandler((request, response, ex) -> problems.write(response, HttpStatus.FORBIDDEN, "Access denied")))
                .oauth2ResourceServer(oauth -> oauth.jwt(jwt -> { })
                        .authenticationEntryPoint((request, response, ex) -> problems.write(response, HttpStatus.UNAUTHORIZED, "Invalid access token"))
                        .accessDeniedHandler((request, response, ex) -> problems.write(response, HttpStatus.FORBIDDEN, "Access denied")));
        return http.build();
    }
}
