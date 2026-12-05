package br.project.mywallet.infrastructure.persistence;

import br.project.mywallet.domain.model.CreditCardInvoice;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ICreditCardInvoiceRepository extends JpaRepository<CreditCardInvoice, Long> {
    @org.springframework.data.jpa.repository.Query("select i.creditCard.uuid from CreditCardInvoice i where i.uuid = :uuid and i.creditCard.wallet.owner.uuid = :ownerUuid")
    Optional<UUID> findCardUuidByInvoiceUuidAndOwnerUuid(UUID uuid, UUID ownerUuid);
    Optional<CreditCardInvoice> findByUuidAndCreditCard_Wallet_Owner_Uuid(UUID uuid, UUID ownerUuid);
    List<CreditCardInvoice> findAllByCreditCard_Wallet_Uuid(UUID walletUuid);
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "transactions")
    List<CreditCardInvoice> findAllByCreditCard_Wallet_UuidAndCreditCard_Wallet_Owner_UuidAndPaymentDateBetween(
            UUID walletUuid, UUID ownerUuid, LocalDate start, LocalDate end);
    Optional<CreditCardInvoice> findByCreditCard_UuidAndCreditCard_Wallet_Owner_UuidAndPaymentDateBetween(
            UUID cardUuid, UUID ownerUuid, LocalDate start, LocalDate end);
}
