package br.project.mywallet.application.financialanalysis.usecase;

import br.project.mywallet.application.auth.CurrentUser;
import br.project.mywallet.domain.model.FinancialAnalysis;
import br.project.mywallet.infrastructure.persistence.IFinancialAnalysisRepository;
import br.project.mywallet.presentation.exception.ResourceNotFoundException;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FinancialAnalysisCacheWriter {
    private final IFinancialAnalysisRepository repository;
    private final CurrentUser user;
    private final Clock clock;

    public FinancialAnalysisCacheWriter(IFinancialAnalysisRepository repository, CurrentUser user, Clock clock) {
        this.repository = repository;
        this.user = user;
        this.clock = clock;
    }

    @Transactional
    public FinancialAnalysis store(UUID target, boolean monthly, String fingerprint, String content) {
        UUID owner = user.uuid();
        if (monthly) repository.insertMonth(UUID.randomUUID(), target, owner, fingerprint, clock.instant(), content);
        else repository.insertYear(UUID.randomUUID(), target, owner, fingerprint, clock.instant(), content);
        return repository.findOwned(target, owner, fingerprint)
                .orElseThrow(() -> new ResourceNotFoundException("Financial period not found: " + target));
    }
}
