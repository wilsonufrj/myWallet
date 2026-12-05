package br.project.mywallet.application.creditcard.usecase;

import br.project.mywallet.application.auth.CurrentUser;
import br.project.mywallet.application.creditcard.query.CreditCardQuery;
import br.project.mywallet.application.dto.CreditCardInvoiceDTO;
import br.project.mywallet.application.wallet.usecase.WalletWriteLock;
import br.project.mywallet.domain.enums.Status;
import br.project.mywallet.infrastructure.mappers.CreditCardMapper;
import br.project.mywallet.infrastructure.persistence.ICreditCardInvoiceRepository;
import br.project.mywallet.presentation.exception.ResourceNotFoundException;
import java.time.YearMonth;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CreditCardInvoicePaymentUseCase {
    private final WalletWriteLock locks;
    private final CreditCardQuery cards;
    private final CreditCardInvoiceLifecycle lifecycle;
    private final ICreditCardInvoiceRepository invoices;
    private final CurrentUser currentUser;
    private final CreditCardMapper mapper;

    public CreditCardInvoicePaymentUseCase(WalletWriteLock locks, CreditCardQuery cards,
            CreditCardInvoiceLifecycle lifecycle, ICreditCardInvoiceRepository invoices,
            CurrentUser currentUser, CreditCardMapper mapper) {
        this.locks = locks;
        this.cards = cards;
        this.lifecycle = lifecycle;
        this.invoices = invoices;
        this.currentUser = currentUser;
        this.mapper = mapper;
    }

    public CreditCardInvoiceDTO payByUuid(UUID invoiceUuid, Status status) {
        UUID cardUuid = invoices.findCardUuidByInvoiceUuidAndOwnerUuid(invoiceUuid, currentUser.uuid())
                .orElseThrow(() -> new ResourceNotFoundException("Credit card invoice not found"));
        locks.forCreditCard(cardUuid);
        lifecycle.synchronize(cards.getByUuid(cardUuid).getWallet());
        var invoice = invoices.findByUuidAndCreditCard_Wallet_Owner_Uuid(invoiceUuid, currentUser.uuid())
                .orElseThrow(() -> new ResourceNotFoundException("Credit card invoice not found"));
        invoice.changePaymentStatus(status);
        return mapper.toDTO(invoice);
    }

    public CreditCardInvoiceDTO pay(UUID cardUuid, YearMonth month, Status status) {
        locks.forCreditCard(cardUuid);
        lifecycle.synchronize(cards.getByUuid(cardUuid).getWallet());
        var invoice = invoices.findByCreditCard_UuidAndCreditCard_Wallet_Owner_UuidAndPaymentDateBetween(
                cardUuid, currentUser.uuid(), month.atDay(1), month.atEndOfMonth())
                .orElseThrow(() -> new ResourceNotFoundException("Credit card invoice not found"));
        invoice.changePaymentStatus(status);
        return mapper.toDTO(invoice);
    }
}
