package br.project.mywallet.application.goal.query;

import br.project.mywallet.application.auth.CurrentUser;
import br.project.mywallet.application.dto.GoalDTO;
import br.project.mywallet.domain.model.Goal;
import br.project.mywallet.infrastructure.mappers.GoalMapper;
import br.project.mywallet.infrastructure.persistence.IGoalRepository;
import br.project.mywallet.presentation.exception.ResourceNotFoundException;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class GoalQuery {
    private final IGoalRepository repository;
    private final GoalMapper mapper;
    private final CurrentUser currentUser;

    public GoalQuery(IGoalRepository repository, GoalMapper mapper, CurrentUser currentUser) {
        this.repository = repository;
        this.mapper = mapper;
        this.currentUser = currentUser;
    }

    public Goal getByUuid(UUID uuid) {
        return repository.findByUuidAndOwner_Uuid(uuid, currentUser.uuid())
                .orElseThrow(() -> new ResourceNotFoundException("Goal not found: " + uuid));
    }

    public GoalDTO findByUuid(UUID uuid) {
        return mapper.toDTO(getByUuid(uuid));
    }

    public List<GoalDTO> findAll(Integer year) {
        List<Goal> goals = year != null
                ? repository.findAllByOwner_UuidAndYearOrderByIdAsc(currentUser.uuid(), year)
                : repository.findAllByOwner_UuidOrderByYearDescIdAsc(currentUser.uuid());
        return goals.stream().map(mapper::toDTO).toList();
    }
}
