package br.project.mywallet.domain.model;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

class UserTest {
    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"short", "elevenchars", "12345678901"})
    void validatePassword_WhenBelowMinimum_ShouldReject(String password) {
        assertThrows(IllegalArgumentException.class, () -> User.validatePassword(password));
    }

    @Test
    void validatePassword_WhenExceedingBcryptByteLimit_ShouldRejectWithoutTruncation() {
        assertThrows(IllegalArgumentException.class, () -> User.validatePassword("a".repeat(73)));
        assertThrows(IllegalArgumentException.class, () -> User.validatePassword("é".repeat(37)));
        assertDoesNotThrow(() -> User.validatePassword("a".repeat(12)));
        assertDoesNotThrow(() -> User.validatePassword("a".repeat(72)));
        assertDoesNotThrow(() -> User.validatePassword("é".repeat(36)));
    }

    @Test
    void validate_WithValidProfile_ShouldNormalizeEmailAndAllowMissingBirthDate() {
        User user = new User(null, "Ana", " ANA@Example.COM ", null);
        assertDoesNotThrow(user::validateProfile);
        assertEquals("ana@example.com", user.getEmail());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    void validate_WhenNameMissing_ShouldReject(String name) {
        User user = new User(null, name, "ana@example.com", null);
        assertThrows(IllegalArgumentException.class, user::validateProfile);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "invalid", "ana@", "@example.com", "ana@example", "ana @example.com", "a@@example.com"})
    void validate_WhenEmailInvalid_ShouldReject(String email) {
        User user = new User(null, "Ana", email, null);
        assertThrows(IllegalArgumentException.class, user::validateProfile);
    }

    @Test
    void validate_WhenNameOrEmailTooLong_ShouldReject() {
        User user = new User(null, "a".repeat(256), "ana@example.com", null);
        assertThrows(IllegalArgumentException.class, user::validateProfile);
        user.setName("Ana");
        user.setEmail("a".repeat(243) + "@example.com");
        assertThrows(IllegalArgumentException.class, user::validateProfile);
    }

    @Test
    void validate_WhenBirthDateInFuture_ShouldReject() {
        User user = new User(null, "Ana", "ana@example.com", LocalDate.now().plusDays(1));
        assertThrows(IllegalArgumentException.class, user::validateProfile);
        user.setBirthDate(LocalDate.now());
        assertDoesNotThrow(user::validateProfile);
    }
}
