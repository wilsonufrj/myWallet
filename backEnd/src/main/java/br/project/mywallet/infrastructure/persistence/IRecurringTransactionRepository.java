package br.project.mywallet.infrastructure.persistence;

import br.project.mywallet.domain.enums.TransactionType;
import br.project.mywallet.domain.model.RecurringTransaction;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IRecurringTransactionRepository extends JpaRepository<RecurringTransaction, Long> {
    Optional<RecurringTransaction> findByUuidAndActiveTrueAndWallet_Owner_Uuid(UUID uuid, UUID ownerUuid);
    List<RecurringTransaction> findAllByActiveTrueAndWallet_UuidAndWallet_Owner_Uuid(UUID walletUuid, UUID ownerUuid);
    boolean existsByCreditCard_Uuid(UUID creditCardUuid);
    List<RecurringTransaction> findAllByActiveTrueAndWallet_UuidAndWallet_Owner_UuidAndTransactionTypeAndCreditCardIsNullOrderByDescriptionAscUuidAsc(
            UUID walletUuid, UUID ownerUuid, TransactionType transactionType);
}
