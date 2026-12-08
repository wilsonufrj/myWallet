package br.project.mywallet.application.dto;

import java.util.Map;
import java.util.UUID;

public record FinancialSummaryDTO(UUID monthUuid, int year, int month, boolean completed,
        FinancialTotalsDTO planned, FinancialTotalsDTO actual, FinancialTotalsDTO effective,
        Map<String, CategoryTotalsDTO> categories) {
    public record CategoryTotalsDTO(FinancialTotalsDTO planned, FinancialTotalsDTO actual) { }
}
