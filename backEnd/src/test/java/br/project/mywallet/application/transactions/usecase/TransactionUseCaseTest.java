package br.project.mywallet.application.transactions.usecase;

import java.util.UUID;
import br.project.mywallet.application.transactions.query.TransactionQuery;
import br.project.mywallet.application.month.query.MonthQuery;
import br.project.mywallet.presentation.exception.ResourceNotFoundException;
import br.project.mywallet.domain.model.Transaction;
import br.project.mywallet.infrastructure.mappers.TransactionMapper;
import br.project.mywallet.infrastructure.persistence.ITransactionRepository;
import br.project.mywallet.support.TestData;
import br.project.mywallet.support.MapperConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@SpringJUnitConfig(MapperConfig.class)
@ExtendWith(MockitoExtension.class)
class TransactionUseCaseTest {
    @Mock private ITransactionRepository repository;
    @Mock private TransactionQuery query;
    @Mock private MonthQuery parentQuery;
    @Autowired private TransactionMapper mapper;
    private TransactionUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new TransactionUseCase(repository, mapper, query, parentQuery);
    }

    @Test
    void create_ShouldPreserveDataAndRelationshipWithoutReusingId() {
        var source = TestData.transaction();
        var dto = mapper.toDTO(source);
        when(parentQuery.getByUuid(dto.getMonth().getUuid())).thenReturn(source.getMonth());
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        useCase.create(dto);
        var captor = ArgumentCaptor.forClass(Transaction.class);
        verify(repository).save(captor.capture());
        assertNull(captor.getValue().getId());
        assertNotNull(captor.getValue().getUuid());
        assertNotEquals(dto.getUuid(), captor.getValue().getUuid());
        assertEquals(dto.getMonth().getUuid(), captor.getValue().getMonth().getUuid());
        assertFalse(captor.getValue().getIncome());
        assertEquals("Wilson", captor.getValue().getResponsiblePerson());
        assertEquals(dto.getBank(), captor.getValue().getBank());
    }

    @Test
    void create_WhenInvalid_ShouldNotSave() {
        var source = TestData.transaction();
        var dto = mapper.toDTO(source);
        dto.setResponsiblePerson(" ");
        when(parentQuery.getByUuid(dto.getMonth().getUuid())).thenReturn(source.getMonth());
        assertThrows(IllegalArgumentException.class, () -> useCase.create(dto));
        verifyNoInteractions(repository);
    }

    @Test
    void update_ShouldPreserveIdentityAndApplyChanges() {
        var entity = TestData.transaction();
        var originalUuid = entity.getUuid();
        var dto = mapper.toDTO(entity);
        dto.setUuid(UUID.randomUUID());
        dto.setIncome(true);
        dto.setResponsiblePerson("Gabrielle");
        when(query.getByUuid(entity.getUuid())).thenReturn(entity);
        when(parentQuery.getByUuid(dto.getMonth().getUuid())).thenReturn(entity.getMonth());
        when(repository.save(entity)).thenReturn(entity);
        useCase.update(entity.getUuid(), dto);
        assertTrue(entity.getIncome());
        assertEquals("Gabrielle", entity.getResponsiblePerson());
        assertEquals(originalUuid, entity.getUuid());
        verify(repository).save(entity);
    }

    @Test
    void delete_WhenPresent_ShouldDeleteExistingEntity() {
        var entity = TestData.transaction();
        when(query.getByUuid(entity.getUuid())).thenReturn(entity);
        useCase.delete(entity.getUuid());
        verify(repository).delete(entity);
    }

    @Test
    void delete_WhenMissing_ShouldThrowException() {
        when(query.getByUuid(UUID.fromString("00000000-0000-4000-8000-000000000099"))).thenThrow(new ResourceNotFoundException("Missing"));
        assertThrows(ResourceNotFoundException.class, () -> useCase.delete(UUID.fromString("00000000-0000-4000-8000-000000000099")));
        verifyNoInteractions(repository);
    }

    @Test
    void create_WhenParentMissing_ShouldThrowException() {
        var source = TestData.transaction();
        var dto = mapper.toDTO(source);
        when(parentQuery.getByUuid(dto.getMonth().getUuid()))
                .thenThrow(new ResourceNotFoundException("Missing"));
        assertThrows(ResourceNotFoundException.class, () -> useCase.create(dto));
        verifyNoInteractions(repository);
    }

    @Test
    void create_WhenParentNotProvided_ShouldReject() {
        var source = TestData.transaction();
        var dto = mapper.toDTO(source);
        dto.setMonth(null);
        assertThrows(IllegalArgumentException.class, () -> useCase.create(dto));
        verifyNoInteractions(repository, parentQuery);
    }
}
