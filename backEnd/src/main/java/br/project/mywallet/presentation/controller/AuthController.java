package br.project.mywallet.presentation.controller;

import br.project.mywallet.application.auth.query.AuthQuery;
import br.project.mywallet.application.auth.usecase.AuthUseCase;
import br.project.mywallet.application.dto.*;
import br.project.mywallet.application.user.usecase.UserUseCase;
import br.project.mywallet.infrastructure.security.AuthProperties;
import java.time.Clock;
import java.time.Duration;
import org.springframework.http.*;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final UserUseCase users;
    private final AuthUseCase auth;
    private final AuthQuery query;
    private final AuthProperties properties;
    private final Clock clock;
    public AuthController(UserUseCase users, AuthUseCase auth, AuthQuery query, AuthProperties properties, Clock clock) {
        this.users = users; this.auth = auth; this.query = query; this.properties = properties; this.clock = clock;
    }

    @GetMapping("/csrf")
    public ResponseEntity<java.util.Map<String, String>> csrf(CsrfToken token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(java.util.Map.of("token", token.getToken(), "headerName", token.getHeaderName()));
    }

    @PostMapping("/register")
    public ResponseEntity<UserDTO> register(@RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(users.create(request));
    }

    @PostMapping("/login")
    public ResponseEntity<AccessTokenResponse> login(@RequestBody LoginRequest request) {
        return session(auth.login(request));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AccessTokenResponse> refresh(@CookieValue(name = "refreshToken", required = false) String token) {
        return session(auth.refresh(token));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@CookieValue(name = "refreshToken", required = false) String token) {
        auth.logout(token);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO).toString()).build();
    }

    @GetMapping("/me")
    public ResponseEntity<UserDTO> me() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(query.me());
    }

    private ResponseEntity<AccessTokenResponse> session(SessionTokens tokens) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, cookie(tokens.refreshToken(),
                        Duration.between(clock.instant(), tokens.refreshExpiresAt())).toString()).body(tokens.access());
    }

    private ResponseCookie cookie(String value, Duration maxAge) {
        return ResponseCookie.from("refreshToken", value).httpOnly(true).secure(properties.secureCookies())
                .sameSite("Lax").path("/api/auth").maxAge(maxAge.isNegative() ? Duration.ZERO : maxAge).build();
    }
}
