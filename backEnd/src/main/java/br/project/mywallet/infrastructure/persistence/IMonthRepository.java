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
    java.util.List<Month> findAllByWallet_Owner_Uuid(UUID ownerUuid);
    
}
