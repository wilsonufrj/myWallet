package br.project.mywallet.application.dto;

import br.project.mywallet.domain.enums.Status;
import java.math.BigDecimal;
import java.time.LocalDate;

public record CreditCardExpenseRequest(
        LocalDate date,
        String description,
        BigDecimal amount,
        Integer installments,
        String responsiblePerson,
        Status status) {
}
