package br.project.mywallet.domain.model;

public final class DomainValidation {
    private DomainValidation() {
    }

    public static void required(Object value, String field) {
        if (value == null || (value instanceof String text && text.isBlank())) {
            throw new IllegalArgumentException(field + " is required");
        }
    }
}
