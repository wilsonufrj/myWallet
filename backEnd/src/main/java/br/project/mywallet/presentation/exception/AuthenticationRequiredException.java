package br.project.mywallet.presentation.exception;

public class AuthenticationRequiredException extends RuntimeException {
    public AuthenticationRequiredException(String message) { super(message); }
}
