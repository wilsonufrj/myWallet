package br.project.mywallet.application.walletyear.usecase;

import br.project.mywallet.application.creditcard.usecase.CreditCardInvoiceLifecycle;
import br.project.mywallet.application.month.query.FinancialCalendar;
import br.project.mywallet.application.recurringtransaction.usecase.RecurringTransactionSynchronizer;
import br.project.mywallet.application.transactions.usecase.LegacyInstallmentPropagator;
import br.project.mywallet.infrastructure.persistence.IWalletRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Each maintenance stage commits separately so financial validation cannot remove the calendar projection. */
@Service
public class WalletProjectionProcessor {
    private final IWalletRepository wallets;
    private final WalletYearProvisioner years;
    private final FinancialCalendar calendar;
    private final LegacyInstallmentPropagator installments;
    private final RecurringTransactionSynchronizer recurring;
    private final CreditCardInvoiceLifecycle invoices;

    public WalletProjectionProcessor(IWalletRepository wallets, WalletYearProvisioner years, FinancialCalendar calendar,
            LegacyInstallmentPropagator installments, RecurringTransactionSynchronizer recurring,
            CreditCardInvoiceLifecycle invoices) {
        this.wallets = wallets;
        this.years = years;
        this.calendar = calendar;
        this.installments = installments;
        this.recurring = recurring;
        this.invoices = invoices;
    }

    @Transactional
    public void ensureProjection(UUID walletUuid) {
        wallets.lockForProjection(walletUuid).ifPresent(wallet -> {
            int currentYear = calendar.currentMonth().getYear();
            years.ensureYear(wallet, currentYear);
            if (currentYear < 9999) years.ensureYear(wallet, currentYear + 1);
        });
    }

    @Transactional
    public void propagateInstallments(UUID walletUuid) {
        wallets.lockForProjection(walletUuid).ifPresent(wallet -> {
            installments.populate(wallet);
            invoices.synchronize(wallet);
        });
    }

    @Transactional
    public void populateRecurring(UUID walletUuid) {
        wallets.lockForProjection(walletUuid).ifPresent(wallet -> recurring.populate(wallet.getMonths()));
    }
}
