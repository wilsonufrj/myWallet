package br.project.mywallet.infrastructure.security;

import br.project.mywallet.application.auth.CurrentUser;
import br.project.mywallet.presentation.exception.AuthenticationRequiredException;
import java.util.UUID;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

@Component
public class SecurityCurrentUser implements CurrentUser {
    public UUID uuid() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken token && token.isAuthenticated()) {
            try { return UUID.fromString(token.getToken().getSubject()); }
            catch (IllegalArgumentException ignored) { }
        }
        throw new AuthenticationRequiredException("Authentication is required");
    }
}
