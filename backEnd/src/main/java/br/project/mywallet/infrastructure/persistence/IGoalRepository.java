package br.project.mywallet.infrastructure.persistence;

import br.project.mywallet.domain.model.Goal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IGoalRepository extends JpaRepository<Goal, Long> {
    Optional<Goal> findByUuidAndOwner_Uuid(UUID uuid, UUID ownerUuid);
    List<Goal> findAllByOwner_UuidOrderByYearDescIdAsc(UUID ownerUuid);
    List<Goal> findAllByOwner_UuidAndYearOrderByIdAsc(UUID ownerUuid, Integer year);
}
