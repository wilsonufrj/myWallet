package br.project.mywallet.application.dto;

import br.project.mywallet.domain.enums.Status;

public record InvoicePaymentRequest(Status status) { }
