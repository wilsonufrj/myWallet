package br.project.mywallet.application.dto;

import java.util.UUID;
import java.time.LocalDate;

public class UserDTO {
    private UUID uuid;
    private String username;
    private String name;
    private String email;
    private LocalDate birthDate;

    public UserDTO() {
    }

    public UserDTO(UUID uuid, String name, String email, LocalDate birthDate) {
        this.uuid = uuid;
        this.name = name;
        this.email = email;
        this.birthDate = birthDate;
    }

    public UUID getUuid() {
        return uuid;
    }

    public void setUuid(UUID uuid) {
        this.uuid = uuid;
    }

    public String getUsername() { return username; }

    public void setUsername(String username) { this.username = username; }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public LocalDate getBirthDate() {
        return birthDate;
    }

    public void setBirthDate(LocalDate birthDate) {
        this.birthDate = birthDate;
    }
}
