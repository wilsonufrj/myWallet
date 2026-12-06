package br.project.mywallet.infrastructure.persistence;

import java.util.Optional;
import java.util.UUID;
import br.project.mywallet.domain.model.Wallet;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 *
 * @author wilsonramos
 */
public interface IWalletRepository extends JpaRepository<Wallet, Long>{
    @org.springframework.data.jpa.repository.Query("select w.uuid from Wallet w order by w.uuid")
    java.util.List<UUID> findAllUuids();

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select w from Wallet w where w.uuid = :uuid")
    Optional<Wallet> lockForProjection(UUID uuid);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select w from Wallet w where w.uuid = :uuid")
    Optional<Wallet> lockForInvoiceProcessing(UUID uuid);
    Optional<Wallet> findByUuidAndOwner_Uuid(UUID uuid, UUID ownerUuid);
    java.util.List<Wallet> findAllByOwner_Uuid(UUID ownerUuid);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select w from Wallet w where w.uuid = :uuid and w.owner.uuid = :ownerUuid")
    Optional<Wallet> lockByUuidAndOwnerUuid(UUID uuid, UUID ownerUuid);

    @org.springframework.data.jpa.repository.Query("select m.wallet.uuid from Month m where m.uuid = :uuid and m.wallet.owner.uuid = :ownerUuid")
    Optional<UUID> findWalletUuidByMonthUuid(UUID uuid, UUID ownerUuid);

    @org.springframework.data.jpa.repository.Query("select t.month.wallet.uuid from Transaction t where t.uuid = :uuid and t.month.wallet.owner.uuid = :ownerUuid")
    Optional<UUID> findWalletUuidByTransactionUuid(UUID uuid, UUID ownerUuid);

    @org.springframework.data.jpa.repository.Query("select r.wallet.uuid from RecurringTransaction r where r.uuid = :uuid and r.active = true and r.wallet.owner.uuid = :ownerUuid")
    Optional<UUID> findWalletUuidByRecurringUuid(UUID uuid, UUID ownerUuid);

    @org.springframework.data.jpa.repository.Query("select c.wallet.uuid from CreditCard c where c.uuid = :uuid and c.wallet.owner.uuid = :ownerUuid")
    Optional<UUID> findWalletUuidByCreditCardUuid(UUID uuid, UUID ownerUuid);
}
