package br.project.mywallet.application.goal.usecase;

import br.project.mywallet.application.auth.CurrentUser;
import br.project.mywallet.application.dto.GoalDTO;
import br.project.mywallet.application.goal.query.GoalQuery;
import br.project.mywallet.application.user.query.UserQuery;
import br.project.mywallet.application.wallet.query.WalletQuery;
import br.project.mywallet.domain.enums.GoalStatus;
import br.project.mywallet.domain.model.Goal;
import br.project.mywallet.domain.model.Wallet;
import br.project.mywallet.infrastructure.mappers.GoalMapper;
import br.project.mywallet.infrastructure.persistence.IGoalRepository;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class GoalUseCase {
    private final IGoalRepository repository;
    private final GoalMapper mapper;
    private final GoalQuery query;
    private final WalletQuery walletQuery;
    private final CurrentUser currentUser;
    private final UserQuery users;

    public GoalUseCase(
            IGoalRepository repository,
            GoalMapper mapper,
            GoalQuery query,
            WalletQuery walletQuery,
            CurrentUser currentUser,
            UserQuery users) {
        this.repository = repository;
        this.mapper = mapper;
        this.query = query;
        this.walletQuery = walletQuery;
        this.currentUser = currentUser;
        this.users = users;
    }

    public GoalDTO create(GoalDTO dto) {
        Goal entity = mapper.toEntity(dto);
        entity.setId(null);
        entity.setOwner(users.getByUuid(currentUser.uuid()));
        applyFields(entity, dto);
        entity.validate();
        return mapper.toDTO(repository.save(entity));
    }

    public GoalDTO update(UUID uuid, GoalDTO dto) {
        Goal entity = query.getByUuid(uuid);
        applyFields(entity, dto);
        entity.validate();
        return mapper.toDTO(repository.save(entity));
    }

    public void delete(UUID uuid) {
        repository.delete(query.getByUuid(uuid));
    }

    private void applyFields(Goal entity, GoalDTO dto) {
        entity.setTitle(dto.getTitle() != null ? dto.getTitle().trim() : null);
        String desc = dto.getDescription();
        entity.setDescription(desc != null && !desc.isBlank() ? desc.trim() : null);
        entity.setYear(dto.getYear());
        entity.setPeriod(dto.getPeriod());
        entity.setTargetAmount(dto.getTargetAmount());
        entity.setCurrentAmount(dto.getCurrentAmount() != null ? dto.getCurrentAmount() : BigDecimal.ZERO);
        entity.setStatus(dto.getStatus() != null ? dto.getStatus() : GoalStatus.NOT_STARTED);
        Wallet wallet = dto.getWalletUuid() != null ? walletQuery.getByUuid(dto.getWalletUuid()) : null;
        entity.setWallet(wallet);
    }
}
