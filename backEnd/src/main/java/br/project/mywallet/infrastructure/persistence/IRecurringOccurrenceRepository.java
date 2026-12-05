package br.project.mywallet.infrastructure.persistence;

import br.project.mywallet.domain.model.RecurringOccurrence;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IRecurringOccurrenceRepository extends JpaRepository<RecurringOccurrence, Long> {
    Optional<RecurringOccurrence> findByRecurringTransaction_UuidAndMonth_Uuid(UUID recurringUuid, UUID monthUuid);
    List<RecurringOccurrence> findAllByRecurringTransaction_Uuid(UUID recurringUuid);
    boolean existsByMonth_Uuid(UUID monthUuid);
}
