package br.project.mywallet.infrastructure.persistence;

import br.project.mywallet.domain.enums.TransactionType;
import java.util.Optional;
import java.util.UUID;
import br.project.mywallet.domain.model.Transaction;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 *
 * @author wilsonramos
 */
public interface ITransactionRepository extends JpaRepository<Transaction, Long> {
    java.util.List<Transaction> findAllByMonth_Wallet_UuidAndInstallmentsGreaterThanOrderByDateAscInstallmentNumberAscUuidAsc(
            UUID walletUuid, Integer installments);
    Optional<Transaction> findByUuidAndMonth_Wallet_Owner_Uuid(UUID uuid, UUID ownerUuid);
    java.util.List<Transaction> findAllByMonth_Wallet_Owner_Uuid(UUID ownerUuid);
    java.util.List<Transaction> findAllByCreditCard_UuidAndMonth_Wallet_Owner_UuidAndDateGreaterThanEqualAndDateLessThanOrderByDateAscUuidAsc(
            UUID creditCardUuid, UUID ownerUuid, java.time.LocalDate start, java.time.LocalDate end);
    boolean existsByCreditCard_Uuid(UUID creditCardUuid);
    java.util.List<Transaction> findAllByCreditCard_UuidAndInstallmentGroupUuidAndMonth_Wallet_Owner_UuidOrderByInstallmentNumberAsc(
            UUID creditCardUuid, UUID installmentGroupUuid, UUID ownerUuid);
    java.util.List<Transaction> findAllByMonth_Wallet_UuidAndMonth_Wallet_Owner_UuidAndIncomeFalseAndTransactionTypeAndCreditCardIsNullOrderByDateDescUuidAsc(
            UUID walletUuid, UUID ownerUuid, TransactionType transactionType);
    
}
