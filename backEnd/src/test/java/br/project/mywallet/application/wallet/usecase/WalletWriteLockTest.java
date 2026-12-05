package br.project.mywallet.application.wallet.usecase;

import br.project.mywallet.application.auth.CurrentUser;
import br.project.mywallet.infrastructure.persistence.IWalletRepository;
import br.project.mywallet.presentation.exception.ConflictException;
import br.project.mywallet.presentation.exception.ResourceNotFoundException;
import br.project.mywallet.support.TestData;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WalletWriteLockTest {
    @Mock private IWalletRepository wallets;
    @Mock private CurrentUser currentUser;
    private WalletWriteLock locks;
    private final UUID owner = UUID.randomUUID();
    private final UUID targetMonth = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        locks = new WalletWriteLock(wallets, currentUser);
        when(currentUser.uuid()).thenReturn(owner);
    }

    @Test
    void forRecurringTransactionCloning_ShouldLockEachWalletOnceInGlobalOrderAndRecheckSources() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        UUID third = UUID.randomUUID();
        UUID low = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID middle = UUID.fromString("00000000-0000-0000-0000-000000000002");
        UUID high = UUID.fromString("00000000-0000-0000-0000-000000000003");
        when(wallets.findWalletUuidByRecurringUuid(first, owner)).thenReturn(Optional.of(high));
        when(wallets.findWalletUuidByRecurringUuid(second, owner)).thenReturn(Optional.of(low));
        when(wallets.findWalletUuidByRecurringUuid(third, owner)).thenReturn(Optional.of(high));
        when(wallets.lockByUuidAndOwnerUuid(any(), any())).thenReturn(Optional.of(TestData.wallet()));
        locks.forRecurringTransactionCloning(List.of(first, second, third), middle);
        var order = inOrder(wallets);
        order.verify(wallets).findWalletUuidByRecurringUuid(first, owner);
        order.verify(wallets).findWalletUuidByRecurringUuid(second, owner);
        order.verify(wallets).findWalletUuidByRecurringUuid(third, owner);
        order.verify(wallets).lockByUuidAndOwnerUuid(low, owner);
        order.verify(wallets).lockByUuidAndOwnerUuid(middle, owner);
        order.verify(wallets).lockByUuidAndOwnerUuid(high, owner);
        order.verify(wallets).findWalletUuidByRecurringUuid(first, owner);
        order.verify(wallets).findWalletUuidByRecurringUuid(second, owner);
        order.verify(wallets).findWalletUuidByRecurringUuid(third, owner);
        verifyNoMoreInteractions(wallets);
    }

    @Test
    void forRecurringTransactionCloning_WhenSourceIsMissingInactiveOrForeign_ShouldRejectBeforeLocking() {
        UUID source = UUID.randomUUID();
        when(wallets.findWalletUuidByRecurringUuid(source, owner)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class,
                () -> locks.forRecurringTransactionCloning(List.of(source), UUID.randomUUID()));
        verify(wallets, never()).lockByUuidAndOwnerUuid(any(), any());
    }

    @Test
    void forRecurringTransactionCloning_WhenTargetIsForeign_ShouldReject() {
        UUID source = UUID.randomUUID();
        UUID target = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID sourceWallet = UUID.fromString("00000000-0000-0000-0000-000000000002");
        when(wallets.findWalletUuidByRecurringUuid(source, owner)).thenReturn(Optional.of(sourceWallet));
        when(wallets.lockByUuidAndOwnerUuid(target, owner)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> locks.forRecurringTransactionCloning(List.of(source), target));
        verify(wallets, never()).lockByUuidAndOwnerUuid(sourceWallet, owner);
    }

    @Test
    void forRecurringTransactionCloning_WhenSourceDeactivatedWhileWaiting_ShouldReject() {
        UUID source = UUID.randomUUID();
        when(wallets.findWalletUuidByRecurringUuid(source, owner))
                .thenReturn(Optional.of(UUID.randomUUID()), Optional.empty());
        when(wallets.lockByUuidAndOwnerUuid(any(), any())).thenReturn(Optional.of(TestData.wallet()));
        assertThrows(ResourceNotFoundException.class,
                () -> locks.forRecurringTransactionCloning(List.of(source), UUID.randomUUID()));
    }

    @Test
    void forTransactionCloning_ShouldLockAllWalletsOnceInGlobalOrderBeforeRecheckingResources() {
        var first = UUID.randomUUID();
        var second = UUID.randomUUID();
        var third = UUID.randomUUID();
        UUID low = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID middle = UUID.fromString("00000000-0000-0000-0000-000000000002");
        UUID high = UUID.fromString("00000000-0000-0000-0000-000000000003");
        when(wallets.findWalletUuidByMonthUuid(targetMonth, owner)).thenReturn(Optional.of(middle));
        when(wallets.findWalletUuidByTransactionUuid(first, owner)).thenReturn(Optional.of(high));
        when(wallets.findWalletUuidByTransactionUuid(second, owner)).thenReturn(Optional.of(low));
        when(wallets.findWalletUuidByTransactionUuid(third, owner)).thenReturn(Optional.of(high));
        when(wallets.lockByUuidAndOwnerUuid(any(), any())).thenReturn(Optional.of(TestData.wallet()));

        locks.forTransactionCloning(List.of(first, second, third), targetMonth);

        var order = inOrder(wallets);
        order.verify(wallets).findWalletUuidByMonthUuid(targetMonth, owner);
        order.verify(wallets).findWalletUuidByTransactionUuid(first, owner);
        order.verify(wallets).findWalletUuidByTransactionUuid(second, owner);
        order.verify(wallets).findWalletUuidByTransactionUuid(third, owner);
        order.verify(wallets).lockByUuidAndOwnerUuid(low, owner);
        order.verify(wallets).lockByUuidAndOwnerUuid(middle, owner);
        order.verify(wallets).lockByUuidAndOwnerUuid(high, owner);
        order.verify(wallets).findWalletUuidByMonthUuid(targetMonth, owner);
        order.verify(wallets).findWalletUuidByTransactionUuid(first, owner);
        order.verify(wallets).findWalletUuidByTransactionUuid(second, owner);
        order.verify(wallets).findWalletUuidByTransactionUuid(third, owner);
        verifyNoMoreInteractions(wallets);
    }

    @Test
    void forTransactionCloning_WhenTargetBelongsToAnotherUser_ShouldRejectBeforeLocking() {
        when(wallets.findWalletUuidByMonthUuid(targetMonth, owner)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class,
                () -> locks.forTransactionCloning(List.of(UUID.randomUUID()), targetMonth));
        verify(wallets, never()).lockByUuidAndOwnerUuid(any(), any());
    }

    @Test
    void forTransactionCloning_WhenSourceBelongsToAnotherUser_ShouldRejectBeforeLocking() {
        var source = UUID.randomUUID();
        when(wallets.findWalletUuidByMonthUuid(targetMonth, owner)).thenReturn(Optional.of(UUID.randomUUID()));
        when(wallets.findWalletUuidByTransactionUuid(source, owner)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> locks.forTransactionCloning(List.of(source), targetMonth));
        verify(wallets, never()).lockByUuidAndOwnerUuid(any(), any());
    }

    @Test
    void forTransactionCloning_WhenSourceMovesDuringLockAcquisition_ShouldReject() {
        var source = UUID.randomUUID();
        var sourceWallet = UUID.randomUUID();
        var targetWallet = UUID.randomUUID();
        when(wallets.findWalletUuidByMonthUuid(targetMonth, owner)).thenReturn(Optional.of(targetWallet));
        when(wallets.findWalletUuidByTransactionUuid(source, owner))
                .thenReturn(Optional.of(sourceWallet), Optional.of(targetWallet));
        when(wallets.lockByUuidAndOwnerUuid(any(), any())).thenReturn(Optional.of(TestData.wallet()));
        assertThrows(ConflictException.class, () -> locks.forTransactionCloning(List.of(source), targetMonth));
    }

    @Test
    void forTransactionCloning_WhenTargetMovesDuringLockAcquisition_ShouldReject() {
        var source = UUID.randomUUID();
        when(wallets.findWalletUuidByMonthUuid(targetMonth, owner))
                .thenReturn(Optional.of(UUID.randomUUID()), Optional.of(UUID.randomUUID()));
        when(wallets.findWalletUuidByTransactionUuid(source, owner)).thenReturn(Optional.of(UUID.randomUUID()));
        when(wallets.lockByUuidAndOwnerUuid(any(), any())).thenReturn(Optional.of(TestData.wallet()));
        assertThrows(ConflictException.class, () -> locks.forTransactionCloning(List.of(source), targetMonth));
    }
}
