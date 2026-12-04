package br.project.mywallet.application.goal.query;

import br.project.mywallet.application.auth.CurrentUser;
import br.project.mywallet.infrastructure.mappers.GoalMapper;
import br.project.mywallet.infrastructure.persistence.IGoalRepository;
import br.project.mywallet.presentation.exception.ResourceNotFoundException;
import br.project.mywallet.support.MapperConfig;
import br.project.mywallet.support.TestData;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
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
class GoalQueryTest {
    @Mock private IGoalRepository repository;
    @Mock private CurrentUser currentUser;
    private static final UUID OWNER = UUID.randomUUID();
    @Autowired private GoalMapper mapper;
    private GoalQuery query;

    @BeforeEach
    void setUp() {
        when(currentUser.uuid()).thenReturn(OWNER);
        query = new GoalQuery(repository, mapper, currentUser);
    }

    @Test
    void findByUuid_WhenPresent_ShouldReturnDTO() {
        var entity = TestData.goal();
        when(repository.findByUuidAndOwner_Uuid(entity.getUuid(), OWNER)).thenReturn(Optional.of(entity));
        assertEquals(entity.getUuid(), query.findByUuid(entity.getUuid()).getUuid());
    }

    @Test
    void findByUuid_WhenMissing_ShouldThrowException() {
        UUID missing = UUID.fromString("00000000-0000-4000-8000-000000000099");
        when(repository.findByUuidAndOwner_Uuid(missing, OWNER)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> query.findByUuid(missing));
    }

    @Test
    void findAll_WhenYearProvided_ShouldFilterByYear() {
        when(repository.findAllByOwner_UuidAndYearOrderByIdAsc(OWNER, 2026)).thenReturn(List.of(TestData.goal()));
        assertEquals(1, query.findAll(2026).size());
        verify(repository).findAllByOwner_UuidAndYearOrderByIdAsc(OWNER, 2026);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void findAll_WhenYearNull_ShouldReturnAllOwnerGoals() {
        when(repository.findAllByOwner_UuidOrderByYearDescIdAsc(OWNER)).thenReturn(List.of(TestData.goal()));
        assertEquals(1, query.findAll(null).size());
        verify(repository).findAllByOwner_UuidOrderByYearDescIdAsc(OWNER);
        verifyNoMoreInteractions(repository);
    }
}
