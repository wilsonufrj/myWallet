package br.project.mywallet.infrastructure.persistence;

import java.util.Optional;
import java.util.UUID;
import br.project.mywallet.domain.model.Month;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 *
 * @author wilsonramos
 */
public interface IMonthRepository extends JpaRepository<Month, Long>{
    Optional<Month> findByUuidAndWallet_Owner_Uuid(UUID uuid, UUID ownerUuid);
    Optional<Month> findByWallet_UuidAndNameAndYear(UUID walletUuid, String name, Integer year);
    Optional<Month> findByWallet_UuidAndWallet_Owner_UuidAndNameAndYear(
            UUID walletUuid, UUID ownerUuid, String name, Integer year);
    java.util.List<Month> findAllByWallet_Owner_Uuid(UUID ownerUuid);
    java.util.List<Month> findAllByWallet_UuidAndWallet_Owner_Uuid(UUID walletUuid, UUID ownerUuid);
    boolean existsByWallet_UuidAndNameAndYearAndUuidNot(UUID walletUuid, String name, Integer year, UUID uuid);
}
