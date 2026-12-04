package br.project.mywallet.application.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDate;

public record RegisterRequest(String username, String name, String email,
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String password, LocalDate birthDate) {
}
