package br.project.mywallet.application.walletyear.usecase;

import br.project.mywallet.application.dto.WalletDTO;
import br.project.mywallet.application.dto.WalletYearDTO;
import br.project.mywallet.application.recurringtransaction.usecase.RecurringTransactionSynchronizer;
import br.project.mywallet.application.wallet.usecase.WalletWriteLock;
import br.project.mywallet.domain.model.WalletYear;
import br.project.mywallet.infrastructure.mappers.WalletYearMapper;
import br.project.mywallet.infrastructure.persistence.IWalletYearRepository;
import br.project.mywallet.presentation.exception.ConflictException;
import br.project.mywallet.presentation.exception.ResourceNotFoundException;
import br.project.mywallet.support.MapperConfig;
import br.project.mywallet.support.TestData;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@SpringJUnitConfig(MapperConfig.class)
@ExtendWith(MockitoExtension.class)
class WalletYearUseCaseTest {
    @Mock IWalletYearRepository repository;
    @Mock WalletWriteLock locks;
    @Mock RecurringTransactionSynchronizer synchronizer;
    @Autowired WalletYearMapper mapper;
    WalletYearUseCase useCase;
    WalletYearDTO dto;

    @BeforeEach
    void setUp() {
        useCase = new WalletYearUseCase(repository, new WalletYearProvisioner(repository, mock(br.project.mywallet.infrastructure.persistence.IMonthRepository.class)), locks, synchronizer, mapper);
        dto = new WalletYearDTO();
        dto.setUuid(UUID.randomUUID());
        dto.setYear(2028);
        var wallet = new WalletDTO();
        wallet.setUuid(UUID.randomUUID());
        dto.setWallet(wallet);
    }

    @Test
    void create_ShouldGenerateTwelveMonthsAndPopulateRecurringTransactions() {
        var wallet = TestData.wallet();
        when(locks.forWallet(dto.getWallet().getUuid())).thenReturn(wallet);
        when(repository.save(any())).thenAnswer(call -> call.getArgument(0));
        var result = useCase.create(dto);
        assertNotEquals(dto.getUuid(), result.getUuid());
        assertEquals(2028, result.getYear());
        assertEquals(12, result.getMonths().size());
        assertEquals("JANUARY", result.getMonths().get(0).getName());
        assertEquals(wallet.getUuid(), result.getWallet().getUuid());
        assertNull(result.getWallet().getYears());
        assertEquals(result.getUuid(), result.getMonths().get(0).getWalletYearUuid());
        verify(synchronizer).populate(wallet.getYears().get(0).getMonths());
    }

    @Test
    void create_WhenYearAlreadyExists_ShouldRejectWithoutGeneratingDuplicates() {
        var wallet = TestData.wallet();
        when(locks.forWallet(dto.getWallet().getUuid())).thenReturn(wallet);
        when(repository.findByWallet_UuidAndYear(wallet.getUuid(), 2028))
                .thenReturn(Optional.of(new WalletYear(wallet, 2028)));
        assertThrows(ConflictException.class, () -> useCase.create(dto));
        verify(repository, never()).save(any());
        verifyNoInteractions(synchronizer);
    }

    @Test
    void create_WhenYearIsInvalid_ShouldRejectWithoutSaving() {
        when(locks.forWallet(dto.getWallet().getUuid())).thenReturn(TestData.wallet());
        dto.setYear(0);
        assertThrows(IllegalArgumentException.class, () -> useCase.create(dto));
        verifyNoInteractions(repository, synchronizer);
    }

    @Test
    void create_WhenWalletIsMissingOrForeign_ShouldNotSave() {
        when(locks.forWallet(dto.getWallet().getUuid())).thenThrow(new ResourceNotFoundException("Wallet not found"));
        assertThrows(ResourceNotFoundException.class, () -> useCase.create(dto));
        verifyNoInteractions(repository, synchronizer);
    }

    @Test
    void create_WhenWalletReferenceIsAbsent_ShouldReject() {
        dto.setWallet(null);
        assertThrows(IllegalArgumentException.class, () -> useCase.create(dto));
        verifyNoInteractions(locks, repository, synchronizer);
    }
}
