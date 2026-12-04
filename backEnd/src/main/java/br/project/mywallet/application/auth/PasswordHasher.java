package br.project.mywallet.application.auth;

public interface PasswordHasher {
    String encode(String password);
}
