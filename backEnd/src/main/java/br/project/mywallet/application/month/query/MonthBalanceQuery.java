package br.project.mywallet.application.month.query;

import br.project.mywallet.application.auth.CurrentUser;
import br.project.mywallet.application.dto.MonthBalanceDTO;
import br.project.mywallet.domain.model.MonthBalance;
import br.project.mywallet.infrastructure.mappers.MonthBalanceMapper;
import br.project.mywallet.infrastructure.persistence.IMonthRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class MonthBalanceQuery {
    private final MonthQuery months;
    private final IMonthRepository repository;
    private final CurrentUser currentUser;
    private final MonthBalanceMapper mapper;

    public MonthBalanceQuery(MonthQuery months, IMonthRepository repository,
            CurrentUser currentUser, MonthBalanceMapper mapper) {
        this.months = months;
        this.repository = repository;
        this.currentUser = currentUser;
        this.mapper = mapper;
    }

    public MonthBalanceDTO findByMonthUuid(UUID uuid) {
        var month = months.getByUuid(uuid);
        var nextPeriod = month.period().plusMonths(1);
        var walletUuid = month.getWallet().getUuid();
        var ownerUuid = currentUser.uuid();
        var previousPeriod = month.period().minusMonths(1);
        var previous = repository.findByWallet_UuidAndWallet_Owner_UuidAndNameAndYear(
                walletUuid, ownerUuid, previousPeriod.getMonth().name(), previousPeriod.getYear()).orElse(null);
        var next = repository.findByWallet_UuidAndWallet_Owner_UuidAndNameAndYear(
                walletUuid, ownerUuid, nextPeriod.getMonth().name(), nextPeriod.getYear()).orElse(null);
        return mapper.toDTO(MonthBalance.calculate(previous, month, next));
    }
}
