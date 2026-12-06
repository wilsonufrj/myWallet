package br.project.mywallet.application.transactions.usecase;

import br.project.mywallet.application.recurringtransaction.usecase.RecurringTransactionSynchronizer;
import br.project.mywallet.application.walletyear.usecase.WalletYearProvisioner;
import br.project.mywallet.domain.model.Transaction;
import br.project.mywallet.domain.model.WalletYear;
import br.project.mywallet.infrastructure.persistence.IMonthRepository;
import br.project.mywallet.infrastructure.persistence.ITransactionRepository;
import br.project.mywallet.support.TestData;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LegacyInstallmentPropagatorTest {
    @Mock ITransactionRepository transactions;
    @Mock IMonthRepository months;
    @Mock WalletYearProvisioner years;
    @Mock RecurringTransactionSynchronizer recurring;
    LegacyInstallmentPropagator propagator;
    Transaction source;

    @BeforeEach
    void setUp() {
        propagator = new LegacyInstallmentPropagator(transactions, months, years, recurring);
        source = TestData.transaction();
        source.setInstallments(3);
    }

    private void existing(Transaction... entries) {
        when(transactions.findAllByMonth_Wallet_UuidAndInstallmentsGreaterThanOrderByDateAscInstallmentNumberAscUuidAsc(
                source.getMonth().getWallet().getUuid(), 1)).thenReturn(List.of(entries));
    }

    @Test
    void populate_WhenLegacyCopyExists_ShouldReuseItAndGenerateOnlyMissingInstallment() {
        var wallet = source.getMonth().getWallet();
        var year = new WalletYear(wallet, 2027);
        year.fillMonths();
        var copy = TestData.transaction();
        copy.setInstallments(3);
        copy.setMonth(year.getMonths().get(0));
        existing(source, copy);
        when(months.findByWallet_UuidAndNameAndYear(wallet.getUuid(), "FEBRUARY", 2027))
                .thenReturn(Optional.of(year.getMonths().get(1)));

        propagator.populate(wallet);
        propagator.populate(wallet);

        var captor = ArgumentCaptor.forClass(Transaction.class);
        verify(transactions).save(captor.capture());
        assertEquals(3, captor.getValue().getInstallmentNumber());
        assertEquals(source.getAmount(), captor.getValue().getAmount());
        assertEquals(source.getInstallmentGroupUuid(), copy.getInstallmentGroupUuid());
        assertEquals(2, copy.getInstallmentNumber());
        verifyNoInteractions(years, recurring);
    }

    @Test
    void populate_WhenGroupHasMissingMiddleInstallment_ShouldPreserveExistingLastInstallment() {
        var group = UUID.randomUUID();
        source.setInstallmentGroupUuid(group);
        var wallet = source.getMonth().getWallet();
        var year = new WalletYear(wallet, 2027);
        year.fillMonths();
        var last = TestData.transaction();
        last.setInstallments(3);
        last.setInstallmentNumber(3);
        last.setInstallmentGroupUuid(group);
        last.setMonth(year.getMonths().get(1));
        existing(source, last);
        when(months.findByWallet_UuidAndNameAndYear(wallet.getUuid(), "JANUARY", 2027))
                .thenReturn(Optional.of(year.getMonths().get(0)));

        propagator.populate(wallet);

        var captor = ArgumentCaptor.forClass(Transaction.class);
        verify(transactions).save(captor.capture());
        assertEquals(2, captor.getValue().getInstallmentNumber());
        assertEquals(group, captor.getValue().getInstallmentGroupUuid());
        assertTrue(last.isInstallmentScheduleCompleted());
    }

    @Test
    void populate_WhenYearMissing_ShouldCreateYearAndItsRecurringTransactions() {
        existing(source);
        var wallet = source.getMonth().getWallet();
        var year = new WalletYear(wallet, 2027);
        year.fillMonths();
        when(years.ensureYear(wallet, 2027)).thenReturn(year);

        propagator.populate(wallet);

        verify(recurring, atLeastOnce()).populate(year.getMonths());
        verify(transactions, times(2)).save(any());
        assertTrue(source.isInstallmentScheduleCompleted());
    }

    @Test
    void populate_WhenScheduleAlreadyCompleted_ShouldNotRecreateDeletedInstallments() {
        source.completeInstallmentSchedule();
        existing(source);
        propagator.populate(source.getMonth().getWallet());
        verify(transactions, never()).save(any());
        verifyNoInteractions(months, years, recurring);
    }
}
