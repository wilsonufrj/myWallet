package br.project.mywallet.application.transactions.usecase;

import br.project.mywallet.application.auth.CurrentUser;
import br.project.mywallet.application.dto.CloneTransactionsRequest;
import br.project.mywallet.application.month.query.MonthQuery;
import br.project.mywallet.application.transactions.query.TransactionQuery;
import br.project.mywallet.application.wallet.usecase.WalletWriteLock;
import br.project.mywallet.infrastructure.mappers.MonthMapper;
import br.project.mywallet.infrastructure.mappers.TransactionMapper;
import br.project.mywallet.infrastructure.persistence.IMonthRepository;
import br.project.mywallet.infrastructure.persistence.ITransactionRepository;
import br.project.mywallet.presentation.exception.ResourceNotFoundException;
import br.project.mywallet.support.MapperConfig;
import br.project.mywallet.support.TestData;
import java.util.Arrays;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@SpringJUnitConfig(MapperConfig.class)
@ExtendWith(MockitoExtension.class)
class CloneTransactionsUseCaseTest {
    @Mock private ITransactionRepository repository;
    @Mock private IMonthRepository months;
    @Mock private CurrentUser currentUser;
    @Mock private WalletWriteLock locks;
    @Autowired private TransactionMapper mapper;
    @Autowired private MonthMapper monthMapper;
    private CloneTransactionsUseCase useCase;
    private final UUID ownerUuid = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        useCase = new CloneTransactionsUseCase(repository, mapper,
                new TransactionQuery(repository, mapper, currentUser),
                new MonthQuery(months, monthMapper, currentUser), locks, org.mockito.Mockito.mock(br.project.mywallet.application.creditcard.query.CreditCardQuery.class), org.mockito.Mockito.mock(br.project.mywallet.application.creditcard.usecase.CreditCardInvoiceLifecycle.class));
    }

    @Test
    void cloneTransactions_ShouldCopySelectedTransactionsInOrderAndKeepOriginals() {
        var first = TestData.transaction();
        var second = TestData.transaction();
        second.setIncome(true);
        var target = TestData.month();
        var existing = TestData.transaction();
        target.getTransactions().add(existing);
        var request = new CloneTransactionsRequest(List.of(first.getUuid(), second.getUuid()), target.getUuid());
        when(currentUser.uuid()).thenReturn(ownerUuid);
        when(months.findByUuidAndWallet_Owner_Uuid(target.getUuid(), ownerUuid)).thenReturn(Optional.of(target));
        when(repository.findByUuidAndMonth_Wallet_Owner_Uuid(first.getUuid(), ownerUuid)).thenReturn(Optional.of(first));
        when(repository.findByUuidAndMonth_Wallet_Owner_Uuid(second.getUuid(), ownerUuid)).thenReturn(Optional.of(second));
        when(repository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));

        var copies = useCase.cloneTransactions(request);

        assertEquals(2, copies.size());
        assertNotEquals(first.getUuid(), copies.get(0).getUuid());
        assertNotEquals(second.getUuid(), copies.get(1).getUuid());
        assertNotEquals(copies.get(0).getUuid(), copies.get(1).getUuid());
        assertFalse(copies.get(0).getIncome());
        assertTrue(copies.get(1).getIncome());
        assertEquals(target.getUuid(), copies.get(0).getMonth().getUuid());
        assertNotSame(target, first.getMonth());
        assertNotSame(target, second.getMonth());
        assertEquals(3, target.getTransactions().size());
        assertSame(existing, target.getTransactions().get(0));
        var order = inOrder(locks, months, repository);
        order.verify(locks).forTransactionCloning(request.transactionUuids(), target.getUuid());
        order.verify(months).findByUuidAndWallet_Owner_Uuid(target.getUuid(), ownerUuid);
        order.verify(repository).findByUuidAndMonth_Wallet_Owner_Uuid(first.getUuid(), ownerUuid);
        order.verify(repository).findByUuidAndMonth_Wallet_Owner_Uuid(second.getUuid(), ownerUuid);
        order.verify(repository).saveAll(any());
    }

    @Test
    void cloneTransactions_WhenRequestIsInvalid_ShouldRejectBeforeAccessingResources() {
        UUID uuid = UUID.randomUUID();
        var invalid = Arrays.asList(null,
                new CloneTransactionsRequest(null, uuid), new CloneTransactionsRequest(List.of(), uuid),
                new CloneTransactionsRequest(List.of(uuid), null),
                new CloneTransactionsRequest(Arrays.asList(uuid, null), uuid),
                new CloneTransactionsRequest(List.of(uuid, uuid), uuid));
        for (var request : invalid) {
            assertThrows(IllegalArgumentException.class, () -> useCase.cloneTransactions(request));
        }
        verifyNoInteractions(repository, months, locks, currentUser);
    }

    @Test
    void cloneTransactions_WhenTargetIsMissingOrForeign_ShouldNotSave() {
        var targetUuid = UUID.randomUUID();
        when(currentUser.uuid()).thenReturn(ownerUuid);
        when(months.findByUuidAndWallet_Owner_Uuid(targetUuid, ownerUuid)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> useCase.cloneTransactions(
                new CloneTransactionsRequest(List.of(UUID.randomUUID()), targetUuid)));
        verifyNoInteractions(repository);
    }

    @Test
    void cloneTransactions_WhenAnySourceIsMissingOrForeign_ShouldNotSaveAnyCopy() {
        var source = TestData.transaction();
        var target = TestData.month();
        var foreign = TestData.transaction();
        when(currentUser.uuid()).thenReturn(ownerUuid);
        when(months.findByUuidAndWallet_Owner_Uuid(target.getUuid(), ownerUuid)).thenReturn(Optional.of(target));
        when(repository.findByUuidAndMonth_Wallet_Owner_Uuid(source.getUuid(), ownerUuid)).thenReturn(Optional.of(source));
        when(repository.findByUuidAndMonth_Wallet_Owner_Uuid(foreign.getUuid(), ownerUuid)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> useCase.cloneTransactions(
                new CloneTransactionsRequest(List.of(source.getUuid(), foreign.getUuid()), target.getUuid())));

        verify(repository, never()).saveAll(any());
        assertTrue(target.getTransactions().isEmpty());
    }

    @Test
    void cloneTransactions_WhenAnySourceBelongsToTargetWallet_ShouldNotSaveAnyCopy() {
        var first = TestData.transaction();
        var sameWallet = TestData.transaction();
        var target = sameWallet.getMonth();
        when(currentUser.uuid()).thenReturn(ownerUuid);
        when(months.findByUuidAndWallet_Owner_Uuid(target.getUuid(), ownerUuid)).thenReturn(Optional.of(target));
        when(repository.findByUuidAndMonth_Wallet_Owner_Uuid(first.getUuid(), ownerUuid)).thenReturn(Optional.of(first));
        when(repository.findByUuidAndMonth_Wallet_Owner_Uuid(sameWallet.getUuid(), ownerUuid)).thenReturn(Optional.of(sameWallet));
        assertThrows(IllegalArgumentException.class, () -> useCase.cloneTransactions(
                new CloneTransactionsRequest(List.of(first.getUuid(), sameWallet.getUuid()), target.getUuid())));
        verify(repository, never()).saveAll(any());
        assertTrue(target.getTransactions().isEmpty());
    }
}
