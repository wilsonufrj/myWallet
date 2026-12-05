package br.project.mywallet.infrastructure.persistence;

import br.project.mywallet.domain.model.WalletYear;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IWalletYearRepository extends JpaRepository<WalletYear, Long> {
    Optional<WalletYear> findByUuidAndWallet_Owner_Uuid(UUID uuid, UUID ownerUuid);
    Optional<WalletYear> findByWallet_UuidAndYear(UUID walletUuid, Integer year);
    List<WalletYear> findAllByWallet_UuidAndWallet_Owner_UuidOrderByYearAsc(UUID walletUuid, UUID ownerUuid);
}
