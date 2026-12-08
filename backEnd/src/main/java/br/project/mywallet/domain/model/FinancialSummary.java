package br.project.mywallet.domain.model;

import br.project.mywallet.domain.enums.Status;
import java.time.YearMonth;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

public record FinancialSummary(UUID monthUuid, int year, int month, boolean completed,
        FinancialTotals planned, FinancialTotals actual, FinancialTotals effective,
        Map<String, CategoryTotals> categories) {
    public record CategoryTotals(FinancialTotals planned, FinancialTotals actual) { }

    public static FinancialSummary calculate(Month source, YearMonth period, YearMonth reference) {
        FinancialTotals planned = FinancialTotals.zero();
        FinancialTotals actual = FinancialTotals.zero();
        Map<String, CategoryTotals> categories = new TreeMap<>();
        if (source != null) {
            for (Transaction transaction : source.getTransactions()) {
                if (transaction.isInvoicePayment()) continue;
                FinancialTotals value = FinancialTotals.forTransaction(transaction);
                FinancialTotals paid = transaction.getStatus() == Status.PAID ? value : FinancialTotals.zero();
                planned = planned.add(value);
                actual = actual.add(paid);
                String category = transaction.getRecurringCategory() == null
                        ? "UNCLASSIFIED" : transaction.getRecurringCategory().name();
                CategoryTotals previous = categories.getOrDefault(category,
                        new CategoryTotals(FinancialTotals.zero(), FinancialTotals.zero()));
                categories.put(category, new CategoryTotals(previous.planned().add(value), previous.actual().add(paid)));
            }
        }
        boolean completed = period.isBefore(reference);
        return new FinancialSummary(source == null ? null : source.getUuid(), period.getYear(), period.getMonthValue(),
                completed, planned, actual, completed ? actual : planned, Collections.unmodifiableMap(categories));
    }
}
