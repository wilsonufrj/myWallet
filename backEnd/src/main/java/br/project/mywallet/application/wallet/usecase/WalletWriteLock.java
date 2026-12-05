package br.project.mywallet.application.wallet.usecase;

import br.project.mywallet.application.auth.CurrentUser;
import br.project.mywallet.domain.model.Wallet;
import br.project.mywallet.infrastructure.persistence.IWalletRepository;
import br.project.mywallet.presentation.exception.ResourceNotFoundException;
import br.project.mywallet.presentation.exception.ConflictException;
import java.util.Optional;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Serialize financial writes before loading mutable entities or their collections. */
@Component
@Transactional(propagation = Propagation.MANDATORY)
public class WalletWriteLock {
    private final IWalletRepository wallets;
    private final CurrentUser currentUser;

    public WalletWriteLock(IWalletRepository wallets, CurrentUser currentUser) {
        this.wallets = wallets;
        this.currentUser = currentUser;
    }

    public Wallet forWallet(UUID walletUuid) {
        return wallets.lockByUuidAndOwnerUuid(walletUuid, currentUser.uuid())
                .orElseThrow(() -> new ResourceNotFoundException("Wallet not found: " + walletUuid));
    }

    public void forMonth(UUID monthUuid) {
        forMonthChange(monthUuid, null);
    }

    public void forMonthChange(UUID monthUuid, UUID targetWalletUuid) {
        UUID source = require(wallets.findWalletUuidByMonthUuid(monthUuid, currentUser.uuid()), "Month", monthUuid);
        lockOrdered(source, targetWalletUuid);
        requireUnmoved(source, require(wallets.findWalletUuidByMonthUuid(monthUuid, currentUser.uuid()), "Month", monthUuid));
    }

    public void forTransactionChange(UUID transactionUuid, UUID targetMonthUuid) {
        UUID source = require(wallets.findWalletUuidByTransactionUuid(transactionUuid, currentUser.uuid()), "Transaction", transactionUuid);
        UUID target = targetMonthUuid == null ? null
                : require(wallets.findWalletUuidByMonthUuid(targetMonthUuid, currentUser.uuid()), "Month", targetMonthUuid);
        lockOrdered(source, target);
        requireUnmoved(source, require(wallets.findWalletUuidByTransactionUuid(transactionUuid, currentUser.uuid()), "Transaction", transactionUuid));
        if (target != null) {
            requireUnmoved(target, require(wallets.findWalletUuidByMonthUuid(targetMonthUuid, currentUser.uuid()), "Month", targetMonthUuid));
        }
    }

    public void forTransactionCloning(List<UUID> transactionUuids, UUID targetMonthUuid) {
        UUID ownerUuid = currentUser.uuid();
        UUID target = require(wallets.findWalletUuidByMonthUuid(targetMonthUuid, ownerUuid), "Month", targetMonthUuid);
        Map<UUID, UUID> sources = new LinkedHashMap<>();
        for (UUID uuid : transactionUuids) {
            sources.put(uuid, require(wallets.findWalletUuidByTransactionUuid(uuid, ownerUuid), "Transaction", uuid));
        }
        Stream.concat(sources.values().stream(), Stream.of(target)).distinct().sorted().forEach(this::forWallet);
        requireUnmoved(target, require(wallets.findWalletUuidByMonthUuid(targetMonthUuid, ownerUuid), "Month", targetMonthUuid));
        sources.forEach((uuid, walletUuid) -> requireUnmoved(walletUuid,
                require(wallets.findWalletUuidByTransactionUuid(uuid, ownerUuid), "Transaction", uuid)));
    }

    public void forRecurringTransactionCloning(List<UUID> recurringUuids, UUID targetWalletUuid) {
        UUID ownerUuid = currentUser.uuid();
        Map<UUID, UUID> sources = new LinkedHashMap<>();
        for (UUID uuid : recurringUuids) {
            sources.put(uuid, require(wallets.findWalletUuidByRecurringUuid(uuid, ownerUuid), "Recurring transaction", uuid));
        }
        Stream.concat(sources.values().stream(), Stream.of(targetWalletUuid)).distinct().sorted().forEach(this::forWallet);
        sources.forEach((uuid, walletUuid) -> requireUnmoved(walletUuid,
                require(wallets.findWalletUuidByRecurringUuid(uuid, ownerUuid), "Recurring transaction", uuid)));
    }

    public void forRecurringTransaction(UUID recurringUuid) {
        UUID walletUuid = require(wallets.findWalletUuidByRecurringUuid(recurringUuid, currentUser.uuid()),
                "Recurring transaction", recurringUuid);
        forWallet(walletUuid);
    }

    public void forCreditCard(UUID creditCardUuid) {
        UUID walletUuid = require(wallets.findWalletUuidByCreditCardUuid(creditCardUuid, currentUser.uuid()),
                "Credit card", creditCardUuid);
        forWallet(walletUuid);
    }

    private void lockOrdered(UUID source, UUID target) {
        Stream.of(source, target).filter(java.util.Objects::nonNull).distinct().sorted().forEach(this::forWallet);
    }

    private void requireUnmoved(UUID lockedWallet, UUID currentWallet) {
        if (!lockedWallet.equals(currentWallet)) {
            throw new ConflictException("Resource moved to another wallet; retry the operation");
        }
    }

    private UUID require(Optional<UUID> value, String resource, UUID uuid) {
        return value.orElseThrow(() -> new ResourceNotFoundException(resource + " not found: " + uuid));
    }
}
