package br.project.mywallet.application.dto;

import java.math.BigDecimal;

public record CreditCardLimitRequest(BigDecimal creditLimit) {
}
