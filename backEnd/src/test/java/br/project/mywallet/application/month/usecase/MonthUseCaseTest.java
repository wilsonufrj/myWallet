package br.project.mywallet.application.month.usecase;

import java.util.UUID;
import br.project.mywallet.application.month.query.MonthQuery;
import br.project.mywallet.application.wallet.query.WalletQuery;
import br.project.mywallet.presentation.exception.ResourceNotFoundException;
import br.project.mywallet.domain.model.Month;
import br.project.mywallet.infrastructure.mappers.MonthMapper;
import br.project.mywallet.infrastructure.persistence.IMonthRepository;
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
class MonthUseCaseTest {
    @Mock private IMonthRepository repository;
    @Mock private MonthQuery query;
    @Mock private WalletQuery parentQuery;
    @Autowired private MonthMapper mapper;
    @Mock private br.project.mywallet.application.wallet.usecase.WalletWriteLock locks;
    @Mock private br.project.mywallet.infrastructure.persistence.IRecurringOccurrenceRepository occurrences;
    @Mock private br.project.mywallet.application.recurringtransaction.usecase.RecurringTransactionSynchronizer synchronizer;
    @Mock private br.project.mywallet.application.walletyear.usecase.WalletYearProvisioner years;
    private MonthUseCase useCase;

    @BeforeEach
    void setUp() {
        lenient().when(years.attach(any())).thenAnswer(call -> {
            Month month = call.getArgument(0);
            var year = new br.project.mywallet.domain.model.WalletYear(month.getWallet(), month.getYear());
            year.addMonth(month);
            return year;
        });
        lenient().when(years.move(any(), anyString(), anyInt(), any())).thenAnswer(call -> {
            Month month = call.getArgument(0);
            month.setName(call.getArgument(1));
            month.setYear(call.getArgument(2));
            month.setWallet(call.getArgument(3));
            var year = new br.project.mywallet.domain.model.WalletYear(month.getWallet(), month.getYear());
            year.addMonth(month);
            return year;
        });
        useCase = new MonthUseCase(repository, mapper, query, parentQuery, locks, synchronizer, occurrences, org.mockito.Mockito.mock(br.project.mywallet.application.creditcard.usecase.CreditCardInvoiceLifecycle.class), years);
    }

    @Test
    void create_ShouldPreserveDataAndRelationshipWithoutReusingId() {
        var source = TestData.month();
        var dto = mapper.toDTO(source);
        when(parentQuery.getByUuid(dto.getWallet().getUuid())).thenReturn(source.getWallet());
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        useCase.create(dto);
        var captor = ArgumentCaptor.forClass(Month.class);
        verify(repository).save(captor.capture());
        assertNull(captor.getValue().getId());
        assertNotNull(captor.getValue().getUuid());
        assertNotEquals(dto.getUuid(), captor.getValue().getUuid());
        assertEquals(dto.getWallet().getUuid(), captor.getValue().getWallet().getUuid());
    }

    @Test
    void create_WhenInvalid_ShouldNotSave() {
        var source = TestData.month();
        var dto = mapper.toDTO(source);
        dto.setName(" ");
        when(parentQuery.getByUuid(dto.getWallet().getUuid())).thenReturn(source.getWallet());
        assertThrows(IllegalArgumentException.class, () -> useCase.create(dto));
        verifyNoInteractions(repository);
    }

    @Test
    void update_ShouldPreserveIdentityAndApplyChanges() {
        var entity = TestData.month();
        var originalUuid = entity.getUuid();
        var dto = mapper.toDTO(entity);
        dto.setUuid(UUID.randomUUID());
        dto.setName("JANUARY");
        when(query.getByUuid(entity.getUuid())).thenReturn(entity);
        when(parentQuery.getByUuid(dto.getWallet().getUuid())).thenReturn(entity.getWallet());
        when(repository.save(entity)).thenReturn(entity);
        useCase.update(entity.getUuid(), dto);
        assertEquals("JANUARY", entity.getName());
        assertEquals(originalUuid, entity.getUuid());
        verify(repository).save(entity);
    }

    @Test
    void delete_WhenPresent_ShouldDeleteExistingEntity() {
        var entity = TestData.month();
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
        var source = TestData.month();
        var dto = mapper.toDTO(source);
        when(parentQuery.getByUuid(dto.getWallet().getUuid()))
                .thenThrow(new ResourceNotFoundException("Missing"));
        assertThrows(ResourceNotFoundException.class, () -> useCase.create(dto));
        verifyNoInteractions(repository);
    }

    @Test
    void create_WhenParentNotProvided_ShouldReject() {
        var source = TestData.month();
        var dto = mapper.toDTO(source);
        dto.setWallet(null);
        assertThrows(IllegalArgumentException.class, () -> useCase.create(dto));
        verifyNoInteractions(repository, parentQuery);
    }
}
