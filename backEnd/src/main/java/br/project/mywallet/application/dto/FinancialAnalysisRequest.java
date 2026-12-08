package br.project.mywallet.application.dto;

import java.util.List;
import java.util.Map;

/** Only aggregate financial data crosses the external service boundary. */
public record FinancialAnalysisRequest(int schemaVersion, String scope, int year, Integer month,
        String referenceMonth, String currency, String language, List<Period> months) {
    public record Period(int year, int month, boolean completed, FinancialTotalsDTO planned,
            FinancialTotalsDTO actual, FinancialTotalsDTO effective,
            Map<String, FinancialSummaryDTO.CategoryTotalsDTO> categories) { }
}
