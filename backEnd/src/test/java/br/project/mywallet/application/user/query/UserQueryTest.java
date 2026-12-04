package br.project.mywallet.application.user.query;

import java.util.UUID;
import br.project.mywallet.domain.model.User;
import br.project.mywallet.infrastructure.mappers.UserMapper;
import br.project.mywallet.infrastructure.persistence.IUserRepository;
import br.project.mywallet.presentation.exception.ResourceNotFoundException;
import br.project.mywallet.support.MapperConfig;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringJUnitConfig(MapperConfig.class)
@ExtendWith(MockitoExtension.class)
class UserQueryTest {
    @Mock private IUserRepository repository;
    @Autowired private UserMapper mapper;

    @Test
    void findByUuid_WhenPresent_ShouldReturnProfile() {
        var birthDate = LocalDate.of(1990, 1, 15);
        var user = new User(1L, "Ana", "ana@example.com", birthDate);
        when(repository.findByUuid(user.getUuid())).thenReturn(Optional.of(user));
        var dto = new UserQuery(repository, mapper).findByUuid(user.getUuid());
        assertEquals(user.getUuid(), dto.getUuid());
        assertEquals("Ana", dto.getName());
        assertEquals("ana@example.com", dto.getEmail());
        assertEquals(birthDate, dto.getBirthDate());
    }

    @Test
    void findByUuid_WhenMissing_ShouldThrowException() {
        when(repository.findByUuid(UUID.fromString("00000000-0000-4000-8000-000000000099"))).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class,
                () -> new UserQuery(repository, mapper).findByUuid(UUID.fromString("00000000-0000-4000-8000-000000000099")));
    }

    @Test
    void findAll_ShouldReturnProfilesWithoutChangingPersistence() {
        when(repository.findAll()).thenReturn(List.of(new User(1L, "Ana", "ana@example.com", null)));
        assertEquals(1, new UserQuery(repository, mapper).findAll().size());
        verify(repository).findAll();
        verifyNoMoreInteractions(repository);
    }
}
