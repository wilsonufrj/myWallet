package br.project.mywallet.application.dto;

import java.time.Instant;
import java.util.List;

public record FinancialAnalysisDTO(String summary, List<FinancialAdviceDTO.AlertDTO> alerts,
        List<FinancialAdviceDTO.RecommendationDTO> recommendations, Instant generatedAt,
        String sourceFingerprint, boolean cached) { }
