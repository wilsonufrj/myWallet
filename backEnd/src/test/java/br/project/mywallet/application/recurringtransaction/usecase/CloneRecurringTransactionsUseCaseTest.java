package br.project.mywallet.application.recurringtransaction.usecase;

import br.project.mywallet.application.auth.CurrentUser;
import br.project.mywallet.application.dto.CloneRecurringTransactionsRequest;
import br.project.mywallet.application.recurringtransaction.query.RecurringTransactionQuery;
import br.project.mywallet.application.wallet.query.WalletQuery;
import br.project.mywallet.application.wallet.usecase.WalletWriteLock;
import br.project.mywallet.domain.enums.RecurringCategory;
import br.project.mywallet.domain.enums.PaymentMethod;
import br.project.mywallet.domain.enums.TransactionType;
import br.project.mywallet.infrastructure.mappers.RecurringTransactionMapper;
import br.project.mywallet.infrastructure.mappers.WalletMapper;
import br.project.mywallet.infrastructure.persistence.IRecurringTransactionRepository;
import br.project.mywallet.infrastructure.persistence.IWalletRepository;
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
class CloneRecurringTransactionsUseCaseTest {
    @Mock private IRecurringTransactionRepository repository;
    @Mock private IWalletRepository wallets;
    @Mock private CurrentUser currentUser;
    @Mock private WalletWriteLock locks;
    @Mock private RecurringTransactionSynchronizer synchronizer;
    @Mock private br.project.mywallet.application.month.query.FinancialCalendar calendar;
    @Autowired private RecurringTransactionMapper mapper;
    @Autowired private WalletMapper walletMapper;
    private CloneRecurringTransactionsUseCase useCase;
    private final UUID ownerUuid = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        var walletQuery = new WalletQuery(wallets, walletMapper, currentUser);
        useCase = new CloneRecurringTransactionsUseCase(repository, mapper,
                new RecurringTransactionQuery(repository, mapper, currentUser, walletQuery),
                walletQuery, locks, synchronizer, org.mockito.Mockito.mock(br.project.mywallet.application.creditcard.query.CreditCardQuery.class), calendar);
        lenient().when(calendar.currentMonth()).thenReturn(java.time.YearMonth.of(2027, 1));
    }

    @Test
    void cloneRecurringTransactions_ShouldCopySelectedRulesInOrderAndSynchronizeOnlyCopies() {
        var first = TestData.recurring();
        first.setTransactionType(TransactionType.DEBIT);
        var second = TestData.recurring();
        second.setCategory(RecurringCategory.RECURRING_INCOME);
        second.setTransactionType(TransactionType.DEBIT);
        second.setPaymentMethod(PaymentMethod.PIX);
        var target = TestData.wallet();
        var existing = TestData.recurring();
        target.getRecurringTransactions().add(existing);
        var request = new CloneRecurringTransactionsRequest(List.of(first.getUuid(), second.getUuid()), target.getUuid());
        when(currentUser.uuid()).thenReturn(ownerUuid);
        when(wallets.findByUuidAndOwner_Uuid(target.getUuid(), ownerUuid)).thenReturn(Optional.of(target));
        when(repository.findByUuidAndActiveTrueAndWallet_Owner_Uuid(first.getUuid(), ownerUuid)).thenReturn(Optional.of(first));
        when(repository.findByUuidAndActiveTrueAndWallet_Owner_Uuid(second.getUuid(), ownerUuid)).thenReturn(Optional.of(second));
        when(repository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));

        var result = useCase.cloneRecurringTransactions(request);

        assertEquals(2, result.size());
        assertEquals(java.time.YearMonth.of(2027, 1), result.get(0).getStartMonth());
        assertNotEquals(first.getUuid(), result.get(0).getUuid());
        assertNotEquals(second.getUuid(), result.get(1).getUuid());
        assertNotEquals(result.get(0).getUuid(), result.get(1).getUuid());
        assertEquals(target.getUuid(), result.get(0).getWallet().getUuid());
        assertFalse(result.get(0).getIncome());
        assertTrue(result.get(1).getIncome());
        assertEquals(3, target.getRecurringTransactions().size());
        assertSame(existing, target.getRecurringTransactions().get(0));
        assertNotSame(target, first.getWallet());
        assertNotSame(target, second.getWallet());
        var order = inOrder(locks, wallets, repository, synchronizer);
        order.verify(locks).forRecurringTransactionCloning(request.recurringTransactionUuids(), target.getUuid());
        order.verify(wallets).findByUuidAndOwner_Uuid(target.getUuid(), ownerUuid);
        order.verify(repository).findByUuidAndActiveTrueAndWallet_Owner_Uuid(first.getUuid(), ownerUuid);
        order.verify(repository).findByUuidAndActiveTrueAndWallet_Owner_Uuid(second.getUuid(), ownerUuid);
        order.verify(repository).saveAll(any());
        order.verify(synchronizer).synchronize(target.getRecurringTransactions().get(1));
        order.verify(synchronizer).synchronize(target.getRecurringTransactions().get(2));
        verifyNoMoreInteractions(synchronizer);
    }

    @Test
    void cloneRecurringTransactions_WhenRequestIsInvalid_ShouldRejectBeforeAccessingResources() {
        UUID uuid = UUID.randomUUID();
        var invalid = Arrays.asList(null, new CloneRecurringTransactionsRequest(null, uuid),
                new CloneRecurringTransactionsRequest(List.of(), uuid),
                new CloneRecurringTransactionsRequest(List.of(uuid), null),
                new CloneRecurringTransactionsRequest(Arrays.asList(uuid, null), uuid),
                new CloneRecurringTransactionsRequest(List.of(uuid, uuid), uuid));
        for (var request : invalid) {
            assertThrows(IllegalArgumentException.class, () -> useCase.cloneRecurringTransactions(request));
        }
        verifyNoInteractions(repository, wallets, locks, currentUser, synchronizer);
    }

    @Test
    void cloneRecurringTransactions_WhenTargetIsMissingOrForeign_ShouldNotSave() {
        var target = UUID.randomUUID();
        when(currentUser.uuid()).thenReturn(ownerUuid);
        when(wallets.findByUuidAndOwner_Uuid(target, ownerUuid)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> useCase.cloneRecurringTransactions(
                new CloneRecurringTransactionsRequest(List.of(UUID.randomUUID()), target)));
        verifyNoInteractions(repository, synchronizer);
    }

    @Test
    void cloneRecurringTransactions_WhenAnySourceIsMissingInactiveOrForeign_ShouldNotSaveAnyCopy() {
        var first = TestData.recurring();
        first.setTransactionType(TransactionType.DEBIT);
        var missing = UUID.randomUUID();
        var target = TestData.wallet();
        when(currentUser.uuid()).thenReturn(ownerUuid);
        when(wallets.findByUuidAndOwner_Uuid(target.getUuid(), ownerUuid)).thenReturn(Optional.of(target));
        when(repository.findByUuidAndActiveTrueAndWallet_Owner_Uuid(first.getUuid(), ownerUuid)).thenReturn(Optional.of(first));
        when(repository.findByUuidAndActiveTrueAndWallet_Owner_Uuid(missing, ownerUuid)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> useCase.cloneRecurringTransactions(
                new CloneRecurringTransactionsRequest(List.of(first.getUuid(), missing), target.getUuid())));
        verify(repository, never()).saveAll(any());
        verifyNoInteractions(synchronizer);
        assertTrue(target.getRecurringTransactions().isEmpty());
    }

    @Test
    void cloneRecurringTransactions_WhenAnySourceBelongsToTargetWallet_ShouldNotSaveAnyCopy() {
        var first = TestData.recurring();
        first.setTransactionType(TransactionType.DEBIT);
        var sameWallet = TestData.recurring();
        var target = sameWallet.getWallet();
        when(currentUser.uuid()).thenReturn(ownerUuid);
        when(wallets.findByUuidAndOwner_Uuid(target.getUuid(), ownerUuid)).thenReturn(Optional.of(target));
        when(repository.findByUuidAndActiveTrueAndWallet_Owner_Uuid(first.getUuid(), ownerUuid)).thenReturn(Optional.of(first));
        when(repository.findByUuidAndActiveTrueAndWallet_Owner_Uuid(sameWallet.getUuid(), ownerUuid)).thenReturn(Optional.of(sameWallet));
        assertThrows(IllegalArgumentException.class, () -> useCase.cloneRecurringTransactions(
                new CloneRecurringTransactionsRequest(List.of(first.getUuid(), sameWallet.getUuid()), target.getUuid())));
        verify(repository, never()).saveAll(any());
        verifyNoInteractions(synchronizer);
        assertTrue(target.getRecurringTransactions().isEmpty());
    }
}
