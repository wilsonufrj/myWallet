package br.project.mywallet.presentation.controller;

import br.project.mywallet.application.dto.FinancialSummaryDTO;
import br.project.mywallet.application.dto.YearBalanceDTO;
import br.project.mywallet.application.month.query.MonthFinancialSummaryQuery;
import br.project.mywallet.application.walletyear.query.YearBalanceQuery;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class FinancialSummaryController {
    private final MonthFinancialSummaryQuery months;
    private final YearBalanceQuery years;

    public FinancialSummaryController(MonthFinancialSummaryQuery months, YearBalanceQuery years) {
        this.months = months;
        this.years = years;
    }

    @GetMapping("/api/month/{uuid}/summary")
    public FinancialSummaryDTO month(@PathVariable UUID uuid) { return months.findByMonthUuid(uuid); }

    @GetMapping("/api/wallet-year/{uuid}/balance")
    public YearBalanceDTO year(@PathVariable UUID uuid) { return years.findByYearUuid(uuid); }
}
