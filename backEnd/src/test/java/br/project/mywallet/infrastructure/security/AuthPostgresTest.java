package br.project.mywallet.infrastructure.security;

import br.project.mywallet.application.auth.usecase.AuthUseCase;
import br.project.mywallet.application.dto.SessionTokens;
import br.project.mywallet.application.dto.LoginRequest;
import br.project.mywallet.presentation.exception.InvalidRefreshTokenException;
import br.project.mywallet.support.SecurityIntegrationSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=${MYWALLET_TEST_DATABASE_URL}",
        "spring.datasource.username=${MYWALLET_TEST_DATABASE_USER:postgres}",
        "spring.datasource.password=${MYWALLET_TEST_DATABASE_PASSWORD:}",
        "spring.jpa.hibernate.ddl-auto=validate", "spring.flyway.enabled=true"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "MYWALLET_TEST_DATABASE_URL", matches = ".+")
class AuthPostgresTest extends SecurityIntegrationSupport {
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PasswordEncoder passwords;
    @Autowired private JwtDecoder decoder;
    @Autowired private JwtEncoder encoder;
    @Autowired private AuthUseCase auth;
    @Autowired private RefreshTokenGenerator refresh;
    @Autowired private AuthProperties properties;
    private Cookie xsrf;
    private String csrf;

    @BeforeEach
    void loadCsrfCookie() throws Exception {
        var response = mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk())
                .andReturn().getResponse();
        xsrf = response.getCookie("XSRF-TOKEN");
        csrf = mapper.readTree(response.getContentAsString()).get("token").asText();
        assertNotNull(xsrf);
        assertEquals(xsrf.getValue(), csrf);
        assertFalse(xsrf.isHttpOnly());
    }

    private String username() { return "u" + UUID.randomUUID().toString().replace("-", "").substring(0,20); }
    private MockHttpServletRequestBuilder securePost(String path) {
        return post(path).cookie(xsrf).header("X-XSRF-TOKEN", csrf).contentType("application/json");
    }
    private JsonNode json(MvcResult result) throws Exception { return mapper.readTree(result.getResponse().getContentAsString()); }
    private JsonNode register(String username) throws Exception {
        return register(username, username + "@example.com");
    }
    private JsonNode register(String username, String email) throws Exception {
        return json(mvc.perform(securePost("/api/auth/register").content(mapper.writeValueAsString(Map.of(
                "username", username, "name", "Same display name", "email", email, "password", PASSWORD))))
                .andExpect(status().isCreated()).andReturn());
    }
    private MvcResult login(String username) throws Exception {
        return mvc.perform(securePost("/api/auth/login").content(mapper.writeValueAsString(Map.of(
                "username", username, "password", PASSWORD)))).andExpect(status().isOk()).andReturn();
    }
    private String access(MvcResult result) throws Exception { return json(result).get("accessToken").asText(); }
    private String bearer(MvcResult result) throws Exception { return "Bearer " + access(result); }
    private JsonNode wallet(String token) throws Exception {
        return json(mvc.perform(post("/api/wallet").header("Authorization", token).contentType("application/json")
                .content("{\"name\":\"Personal\"}")).andExpect(status().isOk()).andReturn());
    }

    @Test
    void registrationAndLogin_ShouldUseNormalizedUsernameAndNeverExposeCredentials() throws Exception {
        String username = username();
        var user = register(" " + username.toUpperCase(Locale.ROOT) + " ", username + "@example.com");
        assertEquals(username, user.get("username").asText());
        assertFalse(user.has("id")); assertFalse(user.has("password")); assertFalse(user.has("passwordHash"));
        String hash = jdbc.queryForObject("SELECT password_hash FROM users WHERE username = ?", String.class, username);
        assertNotEquals(PASSWORD, hash); assertTrue(hash.startsWith("{bcrypt}$2a$12$"));
        assertTrue(passwords.matches(PASSWORD, hash));
        var session = login(" " + username.toUpperCase(Locale.ROOT) + " ");
        assertEquals("Bearer", json(session).get("tokenType").asText());
        assertEquals(900, json(session).get("expiresIn").asInt());
        assertFalse(json(session).has("refreshToken"));
        assertEquals("no-store", session.getResponse().getHeader("Cache-Control"));
        Cookie cookie = session.getResponse().getCookie("refreshToken");
        assertNotNull(cookie); assertTrue(cookie.isHttpOnly()); assertEquals("/api/auth", cookie.getPath());
        assertTrue(session.getResponse().getHeader("Set-Cookie").contains("SameSite=Lax"));
        assertEquals(64, jdbc.queryForObject("SELECT length(token_hash) FROM refresh_tokens WHERE token_hash = ?",
                Integer.class, refresh.hash(cookie.getValue())));
        var jwt = decoder.decode(access(session));
        assertEquals(user.get("uuid").asText(), jwt.getSubject());
        assertNotNull(jwt.getId()); assertNotNull(jwt.getIssuedAt()); assertNotNull(jwt.getNotBefore());
        mvc.perform(get("/api/auth/me").header("Authorization", bearer(session))).andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(username)).andExpect(jsonPath("$.passwordHash").doesNotExist());
        for (String input : new String[]{username + "@example.com", "Same display name", "not-registered"}) {
            mvc.perform(securePost("/api/auth/login").content(mapper.writeValueAsString(Map.of("username", input, "password", PASSWORD))))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(securePost("/api/auth/login").content(mapper.writeValueAsString(Map.of("username", username, "password", "wrong"))))
                .andExpect(status().isUnauthorized());
        register(username()); // Display names may repeat.
    }

    @Test
    void registration_ShouldRejectInvalidOrDuplicateIdentifiersAndPasswords() throws Exception {
        String username = username(); register(username);
        for (Map<String,Object> request : List.of(
                Map.<String,Object>of("username", username.toUpperCase(Locale.ROOT), "email", "different@example.com"),
                Map.<String,Object>of("username", username(), "email", username.toUpperCase(Locale.ROOT) + "@example.com"))) {
            var body = new HashMap<>(request); body.put("name", "Ana"); body.put("password", PASSWORD);
            mvc.perform(securePost("/api/auth/register").content(mapper.writeValueAsString(body))).andExpect(status().isConflict());
        }
        for (String invalid : new String[]{"ab", "a@b.com", "has space", "x".repeat(33)}) {
            mvc.perform(securePost("/api/auth/register").content(mapper.writeValueAsString(Map.of(
                    "username", invalid, "name", "Ana", "email", "valid@example.com", "password", PASSWORD))))
                    .andExpect(status().isBadRequest());
        }
        for (String password : new String[]{"short", "x".repeat(73), "é".repeat(37)}) {
            mvc.perform(securePost("/api/auth/register").content(mapper.writeValueAsString(Map.of(
                    "username", username(), "name", "Ana", "email", "valid@example.com", "password", password))))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void csrfCorsAndBearer_ShouldProtectBrowserAndApiEntryPoints() throws Exception {
        for (String path : new String[]{"register", "login", "refresh", "logout"}) {
            mvc.perform(post("/api/auth/" + path).contentType("application/json").content("{}"))
                    .andExpect(status().isForbidden()).andExpect(content().contentTypeCompatibleWith("application/problem+json"));
            mvc.perform(post("/api/auth/" + path).cookie(xsrf).header("X-XSRF-TOKEN", "wrong").contentType("application/json").content("{}"))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(post(java.net.URI.create("/api/auth/%6cogin")).contentType("application/json").content("{}"))
                .andExpect(result -> assertTrue(Set.of(400, 403).contains(result.getResponse().getStatus())));
        mvc.perform(get("/api/wallet")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/wallet").cookie(new Cookie("refreshToken", "not-an-access-token"))).andExpect(status().isUnauthorized());
        mvc.perform(options("/api/wallet").header("Origin", "http://localhost:3000")
                .header("Access-Control-Request-Method", "POST").header("Access-Control-Request-Headers", "Authorization,Content-Type"))
                .andExpect(status().isOk()).andExpect(header().string("Access-Control-Allow-Credentials", "true"))
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"));
        mvc.perform(options("/api/wallet").header("Origin", "https://untrusted.example")
                .header("Access-Control-Request-Method", "POST")).andExpect(status().isForbidden());
        mvc.perform(securePost("/api/auth/refresh")).andExpect(status().isUnauthorized());
    }

    private String signedToken(String subject, String issuer, String audience, Instant expires) {
        var claims = JwtClaimsSet.builder().subject(subject).issuer(issuer).audience(List.of(audience))
                .issuedAt(Instant.now().minusSeconds(180)).notBefore(Instant.now().minusSeconds(180))
                .expiresAt(expires).id(UUID.randomUUID().toString()).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(), claims)).getTokenValue();
    }

    @Test
    void jwtValidation_ShouldRejectExpiredAlteredAndInvalidClaims() throws Exception {
        String subject = UUID.randomUUID().toString();
        String valid = signedToken(subject, properties.issuer(), properties.audience(), Instant.now().plusSeconds(600));
        String[] parts = valid.split("\\.");
        String alteredPayload = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"sub\":\"altered\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        var otherKey = new com.nimbusds.jose.jwk.gen.RSAKeyGenerator(2048).generate();
        var foreignEncoder = new NimbusJwtEncoder(new com.nimbusds.jose.jwk.source.ImmutableJWKSet<>(new com.nimbusds.jose.jwk.JWKSet(otherKey)));
        String foreign = foreignEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(),
                JwtClaimsSet.builder().subject(subject).issuer(properties.issuer()).issuedAt(Instant.now())
                        .expiresAt(Instant.now().plusSeconds(600)).build())).getTokenValue();
        for (String token : new String[]{signedToken(subject, properties.issuer(), properties.audience(), Instant.now().minusSeconds(60)),
                signedToken(subject, "wrong", properties.audience(), Instant.now().plusSeconds(600)),
                signedToken(subject, properties.issuer(), "wrong", Instant.now().plusSeconds(600)),
                signedToken("numeric-id", properties.issuer(), properties.audience(), Instant.now().plusSeconds(600)),
                parts[0] + "." + alteredPayload + "." + parts[2], foreign, "not-a-jwt"}) {
            mvc.perform(get("/api/wallet").header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized())
                    .andExpect(content().contentTypeCompatibleWith("application/problem+json"));
        }
    }

    @Test
    void refresh_ShouldRotateAndRevokeWholeFamilyOnReuse() throws Exception {
        String username = username(); register(username); var first = login(username);
        Cookie old = first.getResponse().getCookie("refreshToken");
        Instant originalExpiry = jdbc.queryForObject("SELECT expires_at FROM refresh_tokens WHERE token_hash = ?",
                java.sql.Timestamp.class, refresh.hash(old.getValue())).toInstant();
        var rotated = mvc.perform(securePost("/api/auth/refresh").cookie(old)).andExpect(status().isOk()).andReturn();
        Cookie next = rotated.getResponse().getCookie("refreshToken");
        assertNotEquals(old.getValue(), next.getValue());
        assertEquals(originalExpiry, jdbc.queryForObject("SELECT expires_at FROM refresh_tokens WHERE token_hash = ?",
                java.sql.Timestamp.class, refresh.hash(next.getValue())).toInstant());
        mvc.perform(securePost("/api/auth/refresh").cookie(old)).andExpect(status().isUnauthorized());
        mvc.perform(securePost("/api/auth/refresh").cookie(next)).andExpect(status().isUnauthorized());
    }

    @Test
    void logout_ShouldRevokeOnlyPresentedSessionAndKeepIssuedAccessUntilExpiry() throws Exception {
        String username = username(); register(username);
        var first = login(username); var second = login(username);
        Cookie one = first.getResponse().getCookie("refreshToken"); Cookie two = second.getResponse().getCookie("refreshToken");
        var result = mvc.perform(securePost("/api/auth/logout").cookie(one)).andExpect(status().isNoContent()).andReturn();
        assertEquals(0, result.getResponse().getCookie("refreshToken").getMaxAge());
        mvc.perform(securePost("/api/auth/refresh").cookie(one)).andExpect(status().isUnauthorized());
        mvc.perform(securePost("/api/auth/refresh").cookie(two)).andExpect(status().isOk());
        mvc.perform(get("/api/auth/me").header("Authorization", bearer(first))).andExpect(status().isOk());
        mvc.perform(securePost("/api/auth/logout")).andExpect(status().isNoContent());
    }

    @Test
    void expiredRefresh_ShouldBeRejectedAndPersistFamilyRevocation() throws Exception {
        String username = username(); register(username); var first = login(username);
        Cookie cookie = first.getResponse().getCookie("refreshToken");
        jdbc.update("UPDATE refresh_tokens SET issued_at = now() - interval '8 days', expires_at = now() - interval '1 day' WHERE token_hash = ?", refresh.hash(cookie.getValue()));
        mvc.perform(securePost("/api/auth/refresh").cookie(cookie)).andExpect(status().isUnauthorized());
        assertNotNull(jdbc.queryForObject("SELECT revoked_at FROM refresh_tokens WHERE token_hash = ?", java.sql.Timestamp.class, refresh.hash(cookie.getValue())));
    }

    @Test
    void concurrentRefresh_ShouldAllowOneRotationThenRevokeFamilyOnReplay() throws Exception {
        String username = username(); register(username);
        SessionTokens first = auth.login(new LoginRequest(username, PASSWORD));
        var gate = new CountDownLatch(1); var executor = Executors.newFixedThreadPool(2);
        try {
            Callable<SessionTokens> task = () -> { gate.await(); return auth.refresh(first.refreshToken()); };
            var a = executor.submit(task); var b = executor.submit(task); gate.countDown();
            int successes = 0; int replays = 0; SessionTokens successful = null;
            for (var future : List.of(a,b)) {
                try { successful = future.get(15, TimeUnit.SECONDS); successes++; }
                catch (ExecutionException ex) { assertInstanceOf(InvalidRefreshTokenException.class, ex.getCause()); replays++; }
            }
            assertEquals(1, successes); assertEquals(1, replays);
            final SessionTokens result = successful;
            assertThrows(InvalidRefreshTokenException.class, () -> auth.refresh(result.refreshToken()));
        } finally { executor.shutdownNow(); }
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"username", "email"})
    void concurrentRegistration_ShouldReturnConflictForDuplicateIdentifier(String identifier) throws Exception {
        String username = username(); var gate = new CountDownLatch(1); var executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> task = () -> {
                gate.await();
                return mvc.perform(securePost("/api/auth/register").content(mapper.writeValueAsString(Map.of(
                        "username", identifier.equals("username") ? username : username(), "name", "Ana",
                        "email", identifier.equals("email") ? username + "@example.com" : UUID.randomUUID() + "@example.com", "password", PASSWORD))))
                        .andReturn().getResponse().getStatus();
            };
            var a = executor.submit(task); var b = executor.submit(task); gate.countDown();
            assertEquals(Set.of(201,409), Set.of(a.get(15, TimeUnit.SECONDS), b.get(15, TimeUnit.SECONDS)));
            assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM users WHERE " + identifier + " = ?",
                    Integer.class, identifier.equals("username") ? username : username + "@example.com"));
        } finally { executor.shutdownNow(); }
    }

    @Test
    void ownership_ShouldScopeEveryOperationAndRejectCrossOwnerParents() throws Exception {
        String a = username(), b = username(); register(a); register(b);
        String owner = bearer(login(a)), other = bearer(login(b));
        var ownWallet = wallet(owner); var otherWallet = wallet(other);
        String walletUuid = ownWallet.get("uuid").asText(); String monthUuid = ownWallet.get("months").get(0).get("uuid").asText();
        String otherWalletUuid = otherWallet.get("uuid").asText(); String otherMonthUuid = otherWallet.get("months").get(0).get("uuid").asText();
        var payload = new HashMap<String,Object>(Map.of("date","2027-01-01", "description","Grocery", "amount",100,
                "installments",1, "income",false, "bank","ITAU", "paymentMethod","PIX", "status","PAID", "responsiblePerson","Ana"));
        payload.put("transactionType","DEBIT"); payload.put("month",Map.of("uuid",monthUuid));
        String transactionUuid = json(mvc.perform(post("/api/transaction").header("Authorization",owner).contentType("application/json")
                .content(mapper.writeValueAsString(payload))).andExpect(status().isOk()).andReturn()).get("uuid").asText();
        for (var entry : Map.of("wallet",walletUuid,"month",monthUuid,"transaction",transactionUuid).entrySet()) {
            String path = "/api/" + entry.getKey();
            mvc.perform(get(path+"/"+entry.getValue()).header("Authorization",other)).andExpect(status().isNotFound());
            mvc.perform(delete(path+"/"+entry.getValue()).header("Authorization",other)).andExpect(status().isNotFound());
            mvc.perform(put(path+"/"+entry.getValue()).header("Authorization",other).contentType("application/json").content("{}"))
                    .andExpect(status().isNotFound());
            JsonNode list = json(mvc.perform(get(path).header("Authorization",other)).andExpect(status().isOk()).andReturn());
            for (JsonNode row : list) assertNotEquals(entry.getValue(), row.get("uuid").asText());
        }
        String crossMonth = mapper.writeValueAsString(Map.of("name","JANUARY","year",2027,"wallet",Map.of("uuid",otherWalletUuid)));
        mvc.perform(post("/api/month").header("Authorization",owner).contentType("application/json").content(crossMonth)).andExpect(status().isNotFound());
        mvc.perform(put("/api/month/"+monthUuid).header("Authorization",owner).contentType("application/json").content(crossMonth)).andExpect(status().isNotFound());
        payload.put("month",Map.of("uuid",otherMonthUuid));
        for (var request : List.of(post("/api/transaction"),put("/api/transaction/"+transactionUuid))) {
            mvc.perform(request.header("Authorization",owner).contentType("application/json").content(mapper.writeValueAsString(payload)))
                    .andExpect(status().isNotFound());
        }
        // A forged owner field is ignored; the authenticated subject owns the new wallet.
        var forged = json(mvc.perform(post("/api/wallet").header("Authorization",owner).contentType("application/json")
                .content(mapper.writeValueAsString(Map.of("name","Forged","owner",Map.of("username",b)))))
                .andExpect(status().isOk()).andReturn());
        mvc.perform(get("/api/wallet/"+forged.get("uuid").asText()).header("Authorization",other)).andExpect(status().isNotFound());
        mvc.perform(delete("/api/wallet/"+walletUuid).header("Authorization",owner)).andExpect(status().isNoContent());
        mvc.perform(get("/api/transaction/"+transactionUuid).header("Authorization",owner)).andExpect(status().isNotFound());
        mvc.perform(get("/api/wallet/"+otherWalletUuid).header("Authorization",other)).andExpect(status().isOk());
    }
}
