package br.project.mywallet.application.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record LoginRequest(String username,
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String password) {
}
