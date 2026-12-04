package br.project.mywallet.application.dto;

public record AccessTokenResponse(String accessToken, String tokenType, long expiresIn) {
}
