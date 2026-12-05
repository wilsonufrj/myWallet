package br.project.mywallet.application.wallet.usecase;

import java.util.UUID;
import br.project.mywallet.application.auth.CurrentUser;
import br.project.mywallet.application.user.query.UserQuery;
import br.project.mywallet.application.wallet.query.WalletQuery;
import br.project.mywallet.presentation.exception.ResourceNotFoundException;
import br.project.mywallet.domain.model.Wallet;
import br.project.mywallet.infrastructure.mappers.WalletMapper;
import br.project.mywallet.infrastructure.persistence.IWalletRepository;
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
class WalletUseCaseTest {
    @Mock private IWalletRepository repository;
    @Mock private WalletQuery query;
    @Mock private CurrentUser currentUser;
    @Mock private UserQuery users;
    @Mock private br.project.mywallet.application.month.query.FinancialCalendar calendar;
    @Autowired private WalletMapper mapper;
    @Mock private br.project.mywallet.application.wallet.usecase.WalletWriteLock locks;
    private WalletUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new WalletUseCase(repository, mapper, query, currentUser, users, calendar, locks, org.mockito.Mockito.mock(br.project.mywallet.infrastructure.persistence.ICreditCardInvoiceRepository.class));
        lenient().when(calendar.currentMonth()).thenReturn(java.time.YearMonth.of(2026, 12));
        var owner = TestData.user();
        lenient().when(currentUser.uuid()).thenReturn(owner.getUuid());
        lenient().when(users.getByUuid(owner.getUuid())).thenReturn(owner);
    }

    @Test
    void create_ShouldPreserveDataAndRelationshipWithoutReusingId() {
        var dto = mapper.toDTO(TestData.wallet());
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        useCase.create(dto);
        var captor = ArgumentCaptor.forClass(Wallet.class);
        verify(repository).save(captor.capture());
        assertNull(captor.getValue().getId());
        assertNotNull(captor.getValue().getUuid());
        assertNotEquals(dto.getUuid(), captor.getValue().getUuid());
        assertEquals(24, captor.getValue().getMonths().size());
        assertEquals(java.util.List.of(2026, 2027), captor.getValue().getYears().stream()
                .map(br.project.mywallet.domain.model.WalletYear::getYear).toList());
        assertTrue(captor.getValue().getYears().stream().allMatch(year -> year.getMonths().size() == 12));
        assertTrue(captor.getValue().getMonths().stream().allMatch(month -> month.getWalletYear() != null));
        assertSame(captor.getValue(), captor.getValue().getMonths().get(0).getWallet());
    }

    @Test
    void create_WhenInvalid_ShouldNotSave() {
        var dto = mapper.toDTO(TestData.wallet());
        dto.setName(" ");
        assertThrows(IllegalArgumentException.class, () -> useCase.create(dto));
        verifyNoInteractions(repository);
    }

    @Test
    void update_ShouldPreserveIdentityAndApplyChanges() {
        var entity = TestData.wallet();
        var originalUuid = entity.getUuid();
        var dto = mapper.toDTO(entity);
        dto.setUuid(UUID.randomUUID());
        dto.setName("Updated");
        when(query.getByUuid(entity.getUuid())).thenReturn(entity);
        when(repository.save(entity)).thenReturn(entity);
        useCase.update(entity.getUuid(), dto);
        assertEquals("Updated", entity.getName());
        assertEquals(originalUuid, entity.getUuid());
        verify(repository).save(entity);
    }

    @Test
    void delete_WhenPresent_ShouldDeleteExistingEntity() {
        var entity = TestData.wallet();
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
}
