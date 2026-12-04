package br.project.mywallet.infrastructure.security;

import br.project.mywallet.application.auth.CredentialsAuthenticator;
import br.project.mywallet.application.auth.PasswordHasher;
import java.util.UUID;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class SecurityCredentials implements CredentialsAuthenticator, PasswordHasher {
    private final AuthenticationManager manager;
    private final PasswordEncoder encoder;

    public SecurityCredentials(AuthenticationManager manager, PasswordEncoder encoder) {
        this.manager = manager;
        this.encoder = encoder;
    }

    public UUID authenticate(String username, String password) {
        return UUID.fromString(manager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(username, password)).getName());
    }

    public String encode(String password) { return encoder.encode(password); }
}
