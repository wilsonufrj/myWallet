package br.project.mywallet.application.dto;

import java.util.List;

public record FinancialAdviceDTO(String summary, List<AlertDTO> alerts, List<RecommendationDTO> recommendations) {
    public record AlertDTO(String severity, String message) { }
    public record RecommendationDTO(String title, String description) { }
}
