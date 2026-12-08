package br.project.mywallet.application.financialanalysis.query;

import br.project.mywallet.application.dto.FinancialAnalysisRequest;
import br.project.mywallet.application.month.query.MonthQuery;
import br.project.mywallet.application.walletyear.query.YearBalanceQuery;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class FinancialAnalysisContextQuery {
    private final MonthQuery months;
    private final YearBalanceQuery years;

    public FinancialAnalysisContextQuery(MonthQuery months, YearBalanceQuery years) {
        this.months = months;
        this.years = years;
    }

    public FinancialAnalysisRequest forYear(UUID uuid) { return context(uuid, null); }

    public FinancialAnalysisRequest forMonth(UUID uuid) {
        var month = months.getByUuid(uuid);
        return context(month.getWalletYear().getUuid(), month.period().getMonthValue());
    }

    private FinancialAnalysisRequest context(UUID yearUuid, Integer month) {
        var year = years.findByYearUuid(yearUuid);
        var periods = year.months().stream().map(item -> new FinancialAnalysisRequest.Period(item.year(), item.month(),
                item.completed(), item.planned(), item.actual(), item.effective(), item.categories())).toList();
        return new FinancialAnalysisRequest(1, month == null ? "YEAR" : "MONTH", year.year(), month,
                year.referenceMonth(), "BRL", "pt-BR", periods);
    }
}
