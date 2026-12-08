package br.project.mywallet.application.dto;

import java.util.List;
import java.util.UUID;

public record YearBalanceDTO(UUID walletYearUuid, int year, String referenceMonth,
        List<FinancialSummaryDTO> months, FinancialTotalsDTO planned,
        FinancialTotalsDTO estimated, FinancialTotalsDTO completedActual) { }
