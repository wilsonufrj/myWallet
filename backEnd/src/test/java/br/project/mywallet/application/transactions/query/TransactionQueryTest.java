package br.project.mywallet.application.transactions.query;

import java.util.UUID;
import br.project.mywallet.application.auth.CurrentUser;
import br.project.mywallet.presentation.exception.ResourceNotFoundException;
import br.project.mywallet.infrastructure.mappers.TransactionMapper;
import br.project.mywallet.infrastructure.persistence.ITransactionRepository;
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
class TransactionQueryTest {
    @Mock private ITransactionRepository repository;
    @Mock private CurrentUser currentUser;
    private static final UUID OWNER = UUID.randomUUID();
    @Autowired private TransactionMapper mapper;
    private TransactionQuery query;

    @BeforeEach
    void setUp() {
        when(currentUser.uuid()).thenReturn(OWNER);
        query = new TransactionQuery(repository, mapper, currentUser);
    }

    @Test
    void findByUuid_WhenPresent_ShouldReturnDTO() {
        var entity = TestData.transaction();
        when(repository.findByUuidAndMonth_Wallet_Owner_Uuid(entity.getUuid(), OWNER)).thenReturn(Optional.of(entity));
        assertEquals(entity.getUuid(), query.findByUuid(entity.getUuid()).getUuid());
    }

    @Test
    void findByUuid_WhenMissing_ShouldThrowException() {
        when(repository.findByUuidAndMonth_Wallet_Owner_Uuid(UUID.fromString("00000000-0000-4000-8000-000000000099"), OWNER)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> query.findByUuid(UUID.fromString("00000000-0000-4000-8000-000000000099")));
    }

    @Test
    void findAll_ShouldReturnDTOsWithoutChangingPersistence() {
        when(repository.findAllByMonth_Wallet_Owner_Uuid(OWNER)).thenReturn(List.of(TestData.transaction()));
        assertEquals(1, query.findAll().size());
        verify(repository).findAllByMonth_Wallet_Owner_Uuid(OWNER);
        verifyNoMoreInteractions(repository);
    }
}
