package br.project.mywallet.application.user.usecase;

import java.util.UUID;
import br.project.mywallet.application.auth.PasswordHasher;
import br.project.mywallet.application.dto.RegisterRequest;
import br.project.mywallet.presentation.exception.ConflictException;
import br.project.mywallet.application.dto.UserDTO;
import br.project.mywallet.application.user.query.UserQuery;
import br.project.mywallet.domain.model.User;
import br.project.mywallet.infrastructure.mappers.UserMapper;
import br.project.mywallet.infrastructure.persistence.IUserRepository;
import br.project.mywallet.presentation.exception.ResourceNotFoundException;
import br.project.mywallet.support.MapperConfig;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@SpringJUnitConfig(MapperConfig.class)
@ExtendWith(MockitoExtension.class)
class UserUseCaseTest {
    @Mock private IUserRepository repository;
    @Mock private UserQuery query;
    @Mock private PasswordHasher hasher;
    @Autowired private UserMapper mapper;
    private UserUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new UserUseCase(repository, mapper, query, hasher);
    }

    @Test
    void create_ShouldIgnoreProvidedUuidAndPersistNormalizedProfile() {
        var birthDate = LocalDate.of(1990, 1, 15);
        var dto = new RegisterRequest(" ANA ", "Ana", " ANA@Example.COM ", "Test-password-123", birthDate);
        when(hasher.encode(dto.password())).thenReturn("{bcrypt}encoded-test");
        when(repository.saveAndFlush(any())).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            assertNull(user.getId());
            user.setId(1L);
            return user;
        });
        var result = useCase.create(dto);
        assertNotNull(result.getUuid());
        assertEquals("ana", result.getUsername());
        verify(hasher).encode(dto.password());
        assertEquals("Ana", result.getName());
        assertEquals("ana@example.com", result.getEmail());
        assertEquals(birthDate, result.getBirthDate());
    }

    @Test
    void create_WhenInvalid_ShouldNotAccessPersistence() {
        assertThrows(IllegalArgumentException.class,
                () -> useCase.create(new RegisterRequest("ana", " ", "ana@example.com", "Test-password-123", null)));
        verifyNoInteractions(repository);
    }

    @Test
    void create_WhenEmailAlreadyRegistered_ShouldNotSave() {
        when(repository.existsByEmail("ana@example.com")).thenReturn(true);
        assertThrows(ConflictException.class,
                () -> useCase.create(new RegisterRequest("ana", "Ana", "ANA@Example.COM", "Test-password-123", null)));
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void update_ShouldPreserveIdentityAndApplyProfileChanges() {
        var user = new User(1L, "Ana", "ana@example.com", null);
        when(query.getByUuid(user.getUuid())).thenReturn(user);
        when(repository.save(user)).thenReturn(user);
        var result = useCase.update(user.getUuid(), new UserDTO(UUID.randomUUID(), "Anne", " ANNE@example.com ", LocalDate.of(1995, 2, 3)));
        assertEquals(user.getUuid(), result.getUuid());
        assertEquals("Anne", result.getName());
        assertEquals("anne@example.com", result.getEmail());
        assertEquals(LocalDate.of(1995, 2, 3), result.getBirthDate());
        verify(repository).existsByEmailAndIdNot("anne@example.com", 1L);
    }

    @Test
    void update_WhenEmailUnchanged_ShouldAllowCurrentUser() {
        var user = new User(1L, "Ana", "ana@example.com", null);
        when(query.getByUuid(user.getUuid())).thenReturn(user);
        when(repository.save(user)).thenReturn(user);
        assertEquals("ana@example.com",
                useCase.update(user.getUuid(), new UserDTO(null, "Ana", "ana@example.com", null)).getEmail());
        verify(repository).existsByEmailAndIdNot("ana@example.com", 1L);
    }

    @Test
    void update_WhenEmailBelongsToAnotherUser_ShouldNotSave() {
        var user = new User(1L, "Ana", "ana@example.com", null);
        when(query.getByUuid(user.getUuid())).thenReturn(user);
        when(repository.existsByEmailAndIdNot("other@example.com", 1L)).thenReturn(true);
        assertThrows(IllegalArgumentException.class,
                () -> useCase.update(user.getUuid(), new UserDTO(null, "Ana", "other@example.com", null)));
        verify(repository, never()).save(any());
    }

    @Test
    void update_WhenInvalid_ShouldNotSave() {
        var user = new User(1L, "Ana", "ana@example.com", null);
        when(query.getByUuid(user.getUuid())).thenReturn(user);
        assertThrows(IllegalArgumentException.class,
                () -> useCase.update(user.getUuid(), new UserDTO(null, " ", "ana@example.com", null)));
        verifyNoInteractions(repository);
    }

    @Test
    void update_WhenMissing_ShouldThrowException() {
        when(query.getByUuid(UUID.fromString("00000000-0000-4000-8000-000000000099"))).thenThrow(new ResourceNotFoundException("User not found: 99"));
        assertThrows(ResourceNotFoundException.class,
                () -> useCase.update(UUID.fromString("00000000-0000-4000-8000-000000000099"), new UserDTO(null, "Ana", "ana@example.com", null)));
        verifyNoInteractions(repository);
    }

    @Test
    void delete_WhenPresent_ShouldDeleteExistingUser() {
        var user = new User(1L, "Ana", "ana@example.com", null);
        when(query.getByUuid(user.getUuid())).thenReturn(user);
        useCase.delete(user.getUuid());
        verify(repository).delete(user);
    }

    @Test
    void delete_WhenMissing_ShouldThrowException() {
        when(query.getByUuid(UUID.fromString("00000000-0000-4000-8000-000000000099"))).thenThrow(new ResourceNotFoundException("User not found: 99"));
        assertThrows(ResourceNotFoundException.class, () -> useCase.delete(UUID.fromString("00000000-0000-4000-8000-000000000099")));
        verifyNoInteractions(repository);
    }
}
