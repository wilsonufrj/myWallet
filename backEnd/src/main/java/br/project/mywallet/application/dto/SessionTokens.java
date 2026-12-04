package br.project.mywallet.application.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.time.Instant;

public record SessionTokens(AccessTokenResponse access, @JsonIgnore String refreshToken, Instant refreshExpiresAt) {
}
