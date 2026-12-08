package br.project.mywallet.application.walletyear.query;

import br.project.mywallet.application.dto.YearBalanceDTO;
import br.project.mywallet.application.month.query.FinancialCalendar;
import br.project.mywallet.domain.model.YearBalance;
import br.project.mywallet.infrastructure.mappers.FinancialSummaryMapper;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class YearBalanceQuery {
    private final WalletYearQuery years;
    private final FinancialCalendar calendar;
    private final FinancialSummaryMapper mapper;

    public YearBalanceQuery(WalletYearQuery years, FinancialCalendar calendar, FinancialSummaryMapper mapper) {
        this.years = years;
        this.calendar = calendar;
        this.mapper = mapper;
    }

    public YearBalanceDTO findByYearUuid(UUID uuid) {
        return mapper.toDTO(YearBalance.calculate(years.getByUuid(uuid), calendar.currentMonth()));
    }
}
