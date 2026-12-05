package br.project.mywallet.application.dto;

import br.project.mywallet.domain.enums.InvoiceStatus;

import br.project.mywallet.domain.enums.Bank;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record CreditCardInvoiceDTO(UUID uuid, InvoiceStatus status, UUID paymentTransactionUuid, UUID creditCardUuid, String cardName, Bank bank,
        LocalDate periodStart, LocalDate closingDate, LocalDate paymentDate, BigDecimal total,
        BigDecimal paidTotal, BigDecimal unpaidTotal, List<TransactionDTO> transactions) {
}
