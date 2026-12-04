package br.project.mywallet.application.wallet.usecase;

import java.util.UUID;
import br.project.mywallet.application.auth.CurrentUser;
import br.project.mywallet.application.user.query.UserQuery;
import br.project.mywallet.application.dto.WalletDTO;
import br.project.mywallet.application.wallet.query.WalletQuery;
import br.project.mywallet.domain.model.Wallet;
import br.project.mywallet.domain.model.Month;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import br.project.mywallet.infrastructure.mappers.WalletMapper;
import br.project.mywallet.infrastructure.persistence.IWalletRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class WalletUseCase {
    private final IWalletRepository repository;
    private final WalletMapper mapper;
    private final WalletQuery query;
    private final CurrentUser currentUser;
    private final UserQuery users;

    public WalletUseCase(IWalletRepository repository, WalletMapper mapper, WalletQuery query, CurrentUser currentUser, UserQuery users) {
        this.repository = repository;
        this.mapper = mapper;
        this.query = query;
        this.currentUser = currentUser;
        this.users = users;
    }

    public WalletDTO create(WalletDTO dto) {
        Wallet entity = mapper.toEntity(dto);
        entity.setId(null);
        entity.setOwner(users.getByUuid(currentUser.uuid()));
        entity.validate();
        LocalDate today = LocalDate.now();
        Month month = new Month(
                today.getMonth().name(), today.getYear(), entity, new ArrayList<>());
        entity.setMonths(new ArrayList<>(List.of(month)));
        return mapper.toDTO(repository.save(entity));
    }

    public WalletDTO update(UUID uuid, WalletDTO dto) {
        Wallet entity = query.getByUuid(uuid);
        entity.setName(dto.getName());
        entity.validate();
        return mapper.toDTO(repository.save(entity));
    }

    public void delete(UUID uuid) {
        repository.delete(query.getByUuid(uuid));
    }
}
