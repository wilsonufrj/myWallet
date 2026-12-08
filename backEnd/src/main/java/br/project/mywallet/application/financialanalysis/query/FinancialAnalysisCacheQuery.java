package br.project.mywallet.application.financialanalysis.query;

import br.project.mywallet.application.auth.CurrentUser;
import br.project.mywallet.domain.model.FinancialAnalysis;
import br.project.mywallet.infrastructure.persistence.IFinancialAnalysisRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class FinancialAnalysisCacheQuery {
    private final IFinancialAnalysisRepository repository;
    private final CurrentUser user;

    public FinancialAnalysisCacheQuery(IFinancialAnalysisRepository repository, CurrentUser user) {
        this.repository = repository;
        this.user = user;
    }

    public Optional<FinancialAnalysis> find(UUID target, String fingerprint) {
        return repository.findOwned(target, user.uuid(), fingerprint);
    }
}
