package br.project.mywallet.application.month.query;

import br.project.mywallet.application.dto.FinancialSummaryDTO;
import br.project.mywallet.domain.model.FinancialSummary;
import br.project.mywallet.infrastructure.mappers.FinancialSummaryMapper;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class MonthFinancialSummaryQuery {
    private final MonthQuery months;
    private final FinancialCalendar calendar;
    private final FinancialSummaryMapper mapper;

    public MonthFinancialSummaryQuery(MonthQuery months, FinancialCalendar calendar, FinancialSummaryMapper mapper) {
        this.months = months;
        this.calendar = calendar;
        this.mapper = mapper;
    }

    public FinancialSummaryDTO findByMonthUuid(UUID uuid) {
        var month = months.getByUuid(uuid);
        return mapper.toDTO(FinancialSummary.calculate(month, month.period(), calendar.currentMonth()));
    }
}
