package br.project.mywallet.domain.model;

import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

public record YearBalance(UUID walletYearUuid, int year, String referenceMonth,
        List<FinancialSummary> months, FinancialTotals planned,
        FinancialTotals estimated, FinancialTotals completedActual) {
    public static YearBalance calculate(WalletYear source, YearMonth reference) {
        List<FinancialSummary> months = IntStream.rangeClosed(1, 12).mapToObj(number -> {
            YearMonth period = YearMonth.of(source.getYear(), number);
            Month month = source.getMonths().stream().filter(candidate -> candidate.period().equals(period))
                    .findFirst().orElse(null);
            return FinancialSummary.calculate(month, period, reference);
        }).toList();
        FinancialTotals planned = FinancialTotals.zero();
        FinancialTotals estimated = FinancialTotals.zero();
        FinancialTotals completed = FinancialTotals.zero();
        for (FinancialSummary month : months) {
            planned = planned.add(month.planned());
            estimated = estimated.add(month.effective());
            if (month.completed()) completed = completed.add(month.actual());
        }
        return new YearBalance(source.getUuid(), source.getYear(), reference.toString(), months, planned, estimated, completed);
    }
}
