package br.project.mywallet.domain.model;

import java.math.BigDecimal;

public final class DomainValidation {
    private DomainValidation() {
    }

    public static void text(String value, String field, int maxLength) {
        required(value, field);
        if (value.length() > maxLength) {
            throw new IllegalArgumentException(field + " is too long");
        }
    }

    public static BigDecimal money(BigDecimal value, String field) {
        required(value, field);
        if (value.signum() <= 0 || value.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException(field + " must be positive with at most two decimal places");
        }
        if ((long) value.precision() - value.scale() > 13) {
            throw new IllegalArgumentException(field + " exceeds the supported monetary range");
        }
        return value.setScale(2);
    }

    public static void required(Object value, String field) {
        if (value == null || (value instanceof String text && text.isBlank())) {
            throw new IllegalArgumentException(field + " is required");
        }
    }
}
