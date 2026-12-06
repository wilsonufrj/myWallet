package br.project.mywallet.application.transactions.usecase;

import br.project.mywallet.application.recurringtransaction.usecase.RecurringTransactionSynchronizer;
import br.project.mywallet.application.walletyear.usecase.WalletYearProvisioner;
import br.project.mywallet.domain.model.Transaction;
import br.project.mywallet.domain.model.WalletYear;
import br.project.mywallet.infrastructure.persistence.IMonthRepository;
import br.project.mywallet.infrastructure.persistence.ITransactionRepository;
import br.project.mywallet.support.TestData;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TransactionInstallmentCreatorTest {
    @Mock IMonthRepository months;
    @Mock ITransactionRepository transactions;
    @Mock WalletYearProvisioner years;
    @Mock RecurringTransactionSynchronizer recurring;
    TransactionInstallmentCreator creator;
    Transaction source;

    @BeforeEach
    void setUp() {
        creator = new TransactionInstallmentCreator(months, transactions, years, recurring);
        source = TestData.transaction();
        source.setInstallments(3);
    }

    @Test
    void create_WhenNextYearIsMissing_ShouldPopulateItBeforeSavingAllInstallments() {
        source.setDate(LocalDate.of(2027, 12, 31));
        source.getMonth().setYear(2027);
        var wallet = source.getMonth().getWallet();
        var year = new WalletYear(wallet, 2028);
        year.fillMonths();
        when(years.ensureYear(wallet, 2028)).thenReturn(year);

        var first = creator.create(source);

        var captor = ArgumentCaptor.forClass(Transaction.class);
        var order = inOrder(years, recurring, transactions);
        order.verify(years).ensureYear(wallet, 2028);
        order.verify(recurring).populate(year.getMonths());
        order.verify(transactions, times(3)).save(captor.capture());
        var saved = captor.getAllValues();
        assertSame(saved.get(0), first);
        assertEquals(1, source.getMonth().getTransactions().size());
        assertEquals(1, year.getMonths().get(0).getTransactions().size());
        assertEquals(1, year.getMonths().get(1).getTransactions().size());
        assertTrue(year.getMonths().get(2).getTransactions().isEmpty());
        assertEquals(first.getInstallmentGroupUuid(), saved.get(2).getInstallmentGroupUuid());
        assertEquals(3, saved.get(2).getInstallmentNumber());
        verify(months, times(1)).findByWallet_UuidAndNameAndYear(any(), any(), any());
    }

    @Test
    void create_WhenMonthsAlreadyExist_ShouldReuseThemWithoutCreatingOrPopulatingYears() {
        var wallet = source.getMonth().getWallet();
        var year = new WalletYear(wallet, 2027);
        year.fillMonths();
        for (int i = 0; i < 2; i++) {
            var month = year.getMonths().get(i);
            when(months.findByWallet_UuidAndNameAndYear(wallet.getUuid(), month.getName(), 2027))
                    .thenReturn(Optional.of(month));
        }

        creator.create(source);

        verifyNoInteractions(years, recurring);
        verify(transactions, times(3)).save(any());
        assertEquals(1, year.getMonths().get(0).getTransactions().size());
        assertEquals(1, year.getMonths().get(1).getTransactions().size());
    }

    @Test
    void create_WhenPlanIsInvalid_ShouldNotCreateMonthsOrTransactions() {
        source.setInstallments(121);
        assertThrows(IllegalArgumentException.class, () -> creator.create(source));
        verifyNoInteractions(months, transactions, years, recurring);
    }
}
