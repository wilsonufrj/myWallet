package br.project.mywallet.domain.model;

import java.util.List;

public record FinancialAdvice(String summary, List<Alert> alerts, List<Recommendation> recommendations) {
    public enum Severity { INFO, WARNING, CRITICAL }
    public record Alert(Severity severity, String message) { }
    public record Recommendation(String title, String description) { }

    public void validate() {
        requireText(summary, 8000);
        if (alerts == null || recommendations == null || alerts.size() > 20 || recommendations.size() > 20) {
            throw new IllegalArgumentException("Invalid advice lists");
        }
        for (Alert alert : alerts) {
            if (alert == null || alert.severity() == null) throw new IllegalArgumentException("Invalid alert");
            requireText(alert.message(), 2000);
        }
        for (Recommendation recommendation : recommendations) {
            if (recommendation == null) throw new IllegalArgumentException("Invalid recommendation");
            requireText(recommendation.title(), 200);
            requireText(recommendation.description(), 4000);
        }
    }

    private static void requireText(String text, int maximum) {
        if (text == null || text.isBlank() || text.length() > maximum) throw new IllegalArgumentException("Invalid advice text");
    }
}
