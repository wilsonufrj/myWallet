package br.project.mywallet.presentation.exception;

public class InvalidRefreshTokenException extends AuthenticationRequiredException {
    public InvalidRefreshTokenException(String message) { super(message); }
}
