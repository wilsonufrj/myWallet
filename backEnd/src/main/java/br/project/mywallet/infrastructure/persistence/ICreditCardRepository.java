package br.project.mywallet.infrastructure.persistence;

import br.project.mywallet.domain.model.CreditCard;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ICreditCardRepository extends JpaRepository<CreditCard, Long> {
    @org.springframework.data.jpa.repository.Query("select distinct c.wallet.uuid from CreditCard c")
    List<UUID> findWalletsWithCards();
    Optional<CreditCard> findByUuidAndWallet_Owner_Uuid(UUID uuid, UUID ownerUuid);
    List<CreditCard> findAllByWallet_UuidAndWallet_Owner_UuidOrderByNameAscUuidAsc(UUID walletUuid, UUID ownerUuid);
}
