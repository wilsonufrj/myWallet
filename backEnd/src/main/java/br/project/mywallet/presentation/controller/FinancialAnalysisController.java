package br.project.mywallet.presentation.controller;

import br.project.mywallet.application.dto.FinancialAnalysisDTO;
import br.project.mywallet.application.financialanalysis.usecase.FinancialAnalysisUseCase;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

@RestController
public class FinancialAnalysisController {
    private final FinancialAnalysisUseCase useCase;

    public FinancialAnalysisController(FinancialAnalysisUseCase useCase) { this.useCase = useCase; }

    @PostMapping("/api/month/{uuid}/analysis")
    public FinancialAnalysisDTO month(@PathVariable UUID uuid) { return useCase.forMonth(uuid); }

    @PostMapping("/api/wallet-year/{uuid}/analysis")
    public FinancialAnalysisDTO year(@PathVariable UUID uuid) { return useCase.forYear(uuid); }
}
