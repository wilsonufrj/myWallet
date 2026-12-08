package br.project.mywallet.application.dto;

import java.math.BigDecimal;

public record FinancialTotalsDTO(BigDecimal grossIncome, BigDecimal expenses,
        BigDecimal investments, BigDecimal netIncome) { }
