package br.project.mywallet.application.walletyear.usecase;

import br.project.mywallet.application.month.query.FinancialCalendar;
import br.project.mywallet.application.recurringtransaction.usecase.RecurringTransactionSynchronizer;
import br.project.mywallet.application.transactions.usecase.LegacyInstallmentPropagator;
import br.project.mywallet.infrastructure.persistence.IWalletRepository;
import br.project.mywallet.support.TestData;
import java.time.YearMonth;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WalletProjectionProcessorTest {
    @Mock IWalletRepository wallets;
    @Mock WalletYearProvisioner years;
    @Mock FinancialCalendar calendar;
    @Mock LegacyInstallmentPropagator installments;
    @Mock RecurringTransactionSynchronizer recurring;
    @Mock br.project.mywallet.application.creditcard.usecase.CreditCardInvoiceLifecycle invoices;
    WalletProjectionProcessor processor;

    @BeforeEach
    void setUp() { processor = new WalletProjectionProcessor(wallets, years, calendar, installments, recurring, invoices); }

    @Test
    void ensureProjection_WhenDecember_ShouldGuaranteeOnlyCurrentAndNextYear() {
        var wallet = TestData.wallet();
        when(wallets.lockForProjection(wallet.getUuid())).thenReturn(Optional.of(wallet));
        when(calendar.currentMonth()).thenReturn(YearMonth.of(2026, 12));
        processor.ensureProjection(wallet.getUuid());
        var order = inOrder(wallets, years);
        order.verify(wallets).lockForProjection(wallet.getUuid());
        order.verify(years).ensureYear(wallet, 2026);
        order.verify(years).ensureYear(wallet, 2027);
        verifyNoMoreInteractions(years);
        verifyNoInteractions(installments, recurring);
    }

    @Test
    void ensureProjection_WhenStartingOutsideDecember_ShouldAlsoRepairOldWallets() {
        var wallet = TestData.wallet();
        when(wallets.lockForProjection(wallet.getUuid())).thenReturn(Optional.of(wallet));
        when(calendar.currentMonth()).thenReturn(YearMonth.of(2027, 1));
        processor.ensureProjection(wallet.getUuid());
        verify(years).ensureYear(wallet, 2027);
        verify(years).ensureYear(wallet, 2028);
    }

    @Test
    void propagateInstallments_ShouldLockWalletBeforeRepairingLegacyTransactions() {
        var wallet = TestData.wallet();
        when(wallets.lockForProjection(wallet.getUuid())).thenReturn(Optional.of(wallet));
        processor.propagateInstallments(wallet.getUuid());
        var order = inOrder(wallets, installments, invoices);
        order.verify(wallets).lockForProjection(wallet.getUuid());
        order.verify(installments).populate(wallet);
        order.verify(invoices).synchronize(wallet);
    }

    @Test
    void process_WhenWalletWasDeleted_ShouldSkipIt() {
        UUID uuid = UUID.randomUUID();
        processor.ensureProjection(uuid);
        processor.propagateInstallments(uuid);
        processor.populateRecurring(uuid);
        verifyNoInteractions(calendar, years, installments, recurring, invoices);
    }
}
