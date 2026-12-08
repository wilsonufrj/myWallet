package br.project.mywallet.domain.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDate;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;

@Entity
@Table(name = "users", uniqueConstraints = @UniqueConstraint(name = "uk_users_email", columnNames = "email"))
public class User {
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @Column(name = "username", nullable = false, unique = true, length = 32)
    private String username;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "email", nullable = false, length = 254)
    private String email;

    @Column(name = "birth_date")
    private LocalDate birthDate;

    public User() {
    }

    public User(Long id, String name, String email, LocalDate birthDate) {
        this.id = id;
        this.name = name;
        setEmail(email);
        this.birthDate = birthDate;
    }

    @JsonIgnore
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public UUID getUuid() {
        return uuid;
    }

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
        this.email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    }

    public LocalDate getBirthDate() {
        return birthDate;
    }

    public void setBirthDate(LocalDate birthDate) {
        this.birthDate = birthDate;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = normalizeUsername(username);
    }

    public static String normalizeUsername(String username) {
        return username == null ? null : username.strip().toLowerCase(Locale.ROOT);
    }

    @JsonIgnore
    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public static void validatePassword(String password) {
        DomainValidation.required(password, "Password");
        if (password.codePointCount(0, password.length()) < 12
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("Password must contain at least 12 characters and at most 72 UTF-8 bytes");
        }
    }

    public void validate() {
        validateRegistrationProfile();
        DomainValidation.required(passwordHash, "Password hash");
    }

    public void validateRegistrationProfile() {
        validateProfile();
        DomainValidation.required(username, "Username");
        if (!username.matches("[a-z0-9._-]{3,32}")) {
            throw new IllegalArgumentException("Username must contain 3 to 32 letters, numbers, dots, hyphens or underscores");
        }
    }

    public void validateProfile() {
        DomainValidation.required(name, "User name");
        DomainValidation.required(email, "Email");
        if (name.length() > 255) {
            throw new IllegalArgumentException("User name must not exceed 255 characters");
        }
        if (email.length() > 254 || !EMAIL_PATTERN.matcher(email).matches()) {
            throw new IllegalArgumentException("Email must be valid and must not exceed 254 characters");
        }
        if (birthDate != null && birthDate.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Birth date must not be in the future");
        }
    }
}
