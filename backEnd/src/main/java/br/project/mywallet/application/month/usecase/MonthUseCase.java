package br.project.mywallet.application.month.usecase;

import java.util.UUID;
import br.project.mywallet.application.dto.MonthDTO;
import br.project.mywallet.application.month.query.MonthQuery;
import br.project.mywallet.application.wallet.query.WalletQuery;
import br.project.mywallet.domain.model.Month;
import br.project.mywallet.infrastructure.mappers.MonthMapper;
import br.project.mywallet.infrastructure.persistence.IMonthRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class MonthUseCase {
    private final IMonthRepository repository;
    private final MonthMapper mapper;
    private final MonthQuery query;
    private final WalletQuery parentQuery;

    public MonthUseCase(IMonthRepository repository, MonthMapper mapper, MonthQuery query, WalletQuery parentQuery) {
        this.repository = repository;
        this.mapper = mapper;
        this.query = query;
        this.parentQuery = parentQuery;
    }

    public MonthDTO create(MonthDTO dto) {
        Month entity = mapper.toEntity(dto);
        entity.setId(null);
        if (dto.getWallet() == null || dto.getWallet().getUuid() == null) {
            throw new IllegalArgumentException("Wallet is required");
        }
        entity.setWallet(parentQuery.getByUuid(dto.getWallet().getUuid()));
        entity.validate();
        return mapper.toDTO(repository.save(entity));
    }

    public MonthDTO update(UUID uuid, MonthDTO dto) {
        Month entity = query.getByUuid(uuid);
        if (dto.getWallet() == null || dto.getWallet().getUuid() == null) {
            throw new IllegalArgumentException("Wallet is required");
        }
        entity.setWallet(parentQuery.getByUuid(dto.getWallet().getUuid()));
        entity.setName(dto.getName());
        entity.setYear(dto.getYear());
        entity.validate();
        return mapper.toDTO(repository.save(entity));
    }

    public void delete(UUID uuid) {
        repository.delete(query.getByUuid(uuid));
    }
}
