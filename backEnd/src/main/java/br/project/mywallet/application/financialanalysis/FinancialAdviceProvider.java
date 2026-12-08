package br.project.mywallet.application.financialanalysis;

import br.project.mywallet.application.dto.FinancialAnalysisRequest;
import br.project.mywallet.domain.model.FinancialAdvice;

public interface FinancialAdviceProvider {
    FinancialAdvice analyze(FinancialAnalysisRequest request);
}
