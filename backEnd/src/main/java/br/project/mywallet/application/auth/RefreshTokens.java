package br.project.mywallet.application.auth;

import java.time.Duration;

public interface RefreshTokens {
    String generate();
    String hash(String value);
    Duration lifetime();
}
