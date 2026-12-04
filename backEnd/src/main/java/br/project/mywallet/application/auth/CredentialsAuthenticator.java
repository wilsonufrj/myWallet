package br.project.mywallet.application.auth;

import java.util.UUID;

public interface CredentialsAuthenticator {
    UUID authenticate(String username, String password);
}
