package br.project.mywallet.application.creditcard.usecase;

import br.project.mywallet.infrastructure.persistence.IWalletRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CreditCardInvoiceProcessor {
    private final IWalletRepository wallets;
    private final CreditCardInvoiceLifecycle lifecycle;

    public CreditCardInvoiceProcessor(IWalletRepository wallets, CreditCardInvoiceLifecycle lifecycle) {
        this.wallets = wallets;
        this.lifecycle = lifecycle;
    }

    @Transactional
    public void process(UUID walletUuid) {
        wallets.lockForInvoiceProcessing(walletUuid).ifPresent(lifecycle::synchronize);
    }
}
