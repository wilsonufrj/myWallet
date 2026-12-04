package br.project.mywallet.application.month.query;

import java.util.UUID;
import br.project.mywallet.application.auth.CurrentUser;
import br.project.mywallet.presentation.exception.ResourceNotFoundException;
import br.project.mywallet.infrastructure.mappers.MonthMapper;
import br.project.mywallet.infrastructure.persistence.IMonthRepository;
import br.project.mywallet.support.TestData;
import br.project.mywallet.support.MapperConfig;
import java.util.List;
import java.util.Optional;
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
class MonthQueryTest {
    @Mock private IMonthRepository repository;
    @Mock private CurrentUser currentUser;
    private static final UUID OWNER = UUID.randomUUID();
    @Autowired private MonthMapper mapper;
    private MonthQuery query;

    @BeforeEach
    void setUp() {
        when(currentUser.uuid()).thenReturn(OWNER);
        query = new MonthQuery(repository, mapper, currentUser);
    }

    @Test
    void findByUuid_WhenPresent_ShouldReturnDTO() {
        var entity = TestData.month();
        when(repository.findByUuidAndWallet_Owner_Uuid(entity.getUuid(), OWNER)).thenReturn(Optional.of(entity));
        assertEquals(entity.getUuid(), query.findByUuid(entity.getUuid()).getUuid());
    }

    @Test
    void findByUuid_WhenMissing_ShouldThrowException() {
        when(repository.findByUuidAndWallet_Owner_Uuid(UUID.fromString("00000000-0000-4000-8000-000000000099"), OWNER)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> query.findByUuid(UUID.fromString("00000000-0000-4000-8000-000000000099")));
    }

    @Test
    void findAll_ShouldReturnDTOsWithoutChangingPersistence() {
        when(repository.findAllByWallet_Owner_Uuid(OWNER)).thenReturn(List.of(TestData.month()));
        assertEquals(1, query.findAll().size());
        verify(repository).findAllByWallet_Owner_Uuid(OWNER);
        verifyNoMoreInteractions(repository);
    }
}
