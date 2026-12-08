package br.project.mywallet.application.financialanalysis.usecase;

import br.project.mywallet.application.dto.*;
import br.project.mywallet.application.financialanalysis.FinancialAdviceProvider;
import br.project.mywallet.application.financialanalysis.query.FinancialAnalysisCacheQuery;
import br.project.mywallet.application.financialanalysis.query.FinancialAnalysisContextQuery;
import br.project.mywallet.domain.model.FinancialAnalysis;
import br.project.mywallet.infrastructure.mappers.FinancialAdviceMapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Database transactions end before the potentially slow external call. */
@Service
public class FinancialAnalysisUseCase {
    private final FinancialAnalysisContextQuery context;
    private final FinancialAnalysisCacheQuery cache;
    private final FinancialAnalysisCacheWriter writer;
    private final FinancialAdviceProvider provider;
    private final FinancialAdviceMapper mapper;
    private final ObjectMapper json;

    public FinancialAnalysisUseCase(FinancialAnalysisContextQuery context, FinancialAnalysisCacheQuery cache,
            FinancialAnalysisCacheWriter writer, FinancialAdviceProvider provider, FinancialAdviceMapper mapper, ObjectMapper json) {
        this.context = context;
        this.cache = cache;
        this.writer = writer;
        this.provider = provider;
        this.mapper = mapper;
        this.json = json;
    }

    public FinancialAnalysisDTO forYear(UUID uuid) { return analyze(uuid, false); }
    public FinancialAnalysisDTO forMonth(UUID uuid) { return analyze(uuid, true); }

    private FinancialAnalysisDTO analyze(UUID uuid, boolean monthly) {
        FinancialAnalysisRequest request = monthly ? context.forMonth(uuid) : context.forYear(uuid);
        String fingerprint = fingerprint(request);
        var existing = cache.find(uuid, fingerprint);
        if (existing.isPresent()) return response(existing.get(), true);
        var advice = provider.analyze(request);
        advice.validate();
        var dto = mapper.toDTO(advice);
        try {
            return response(writer.store(uuid, monthly, fingerprint, json.writeValueAsString(dto)), false);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Cannot serialize financial advice", ex);
        }
    }

    private String fingerprint(FinancialAnalysisRequest request) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json.writeValueAsBytes(request)));
        } catch (JsonProcessingException | NoSuchAlgorithmException ex) {
            throw new IllegalStateException("Cannot fingerprint financial context", ex);
        }
    }

    private FinancialAnalysisDTO response(FinancialAnalysis analysis, boolean cached) {
        try {
            var body = json.readValue(analysis.getContent(), FinancialAdviceDTO.class);
            return new FinancialAnalysisDTO(body.summary(), body.alerts(), body.recommendations(),
                    analysis.getGeneratedAt(), analysis.getSourceFingerprint(), cached);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Cannot read financial advice", ex);
        }
    }
}
