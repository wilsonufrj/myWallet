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
    Optional<Wallet> findByUuidAndOwner_Uuid(UUID uuid, UUID ownerUuid);
    java.util.List<Wallet> findAllByOwner_Uuid(UUID ownerUuid);
    
}
