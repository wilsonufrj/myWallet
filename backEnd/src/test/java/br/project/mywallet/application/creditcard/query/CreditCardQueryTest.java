package br.project.mywallet.application.creditcard.query;

import br.project.mywallet.application.auth.CurrentUser;
import br.project.mywallet.application.month.query.MonthQuery;
import br.project.mywallet.application.wallet.query.WalletQuery;
import br.project.mywallet.domain.enums.Bank;
import br.project.mywallet.domain.enums.TransactionType;
import br.project.mywallet.domain.model.CreditCard;
import br.project.mywallet.infrastructure.mappers.CreditCardMapper;
import br.project.mywallet.infrastructure.mappers.RecurringTransactionMapper;
import br.project.mywallet.infrastructure.mappers.TransactionMapper;
import br.project.mywallet.infrastructure.persistence.ICreditCardRepository;
import br.project.mywallet.infrastructure.persistence.IRecurringTransactionRepository;
import br.project.mywallet.infrastructure.persistence.ITransactionRepository;
import br.project.mywallet.presentation.exception.ResourceNotFoundException;
import br.project.mywallet.support.MapperConfig;
import br.project.mywallet.support.TestData;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringJUnitConfig(MapperConfig.class)
@ExtendWith(MockitoExtension.class)
class CreditCardQueryTest {
    @Mock br.project.mywallet.infrastructure.persistence.ICreditCardInvoiceRepository invoiceRepository;
    @Mock ICreditCardRepository repository;
    @Mock ITransactionRepository transactions;
    @Mock IRecurringTransactionRepository recurring;
    @Mock CurrentUser currentUser;
    @Mock WalletQuery wallets;
    @Mock MonthQuery months;
    @Autowired CreditCardMapper mapper;
    @Autowired TransactionMapper transactionMapper;
    @Autowired RecurringTransactionMapper recurringMapper;
    CreditCardQuery query;
    UUID owner = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        query = new CreditCardQuery(repository, transactions, recurring, mapper,
                transactionMapper, recurringMapper, currentUser, wallets, months, invoiceRepository);
    }

    private CreditCard card() {
        var card = new CreditCard();
        card.setWallet(TestData.wallet());
        card.setName("Personal");
        card.setBank(Bank.NUBANK);
        card.setPaymentDay(10);
        return card;
    }

    @Test
    void findInvoice_ShouldScopeCardAndPurchasesToOwnerAndClosingBoundaries() {
        var card = card();
        when(currentUser.uuid()).thenReturn(owner);
        when(repository.findByUuidAndWallet_Owner_Uuid(card.getUuid(), owner)).thenReturn(Optional.of(card));
        var purchase = TestData.transaction();
        purchase.setDate(LocalDate.of(2026, 12, 4));
        purchase.setCreditCard(card);
        var persisted = new br.project.mywallet.domain.model.CreditCardInvoice(card,
                card.invoice(YearMonth.of(2027, 1), List.of()));
        purchase.setCreditCardInvoice(persisted);
        when(invoiceRepository.findByCreditCard_UuidAndCreditCard_Wallet_Owner_UuidAndPaymentDateBetween(
                card.getUuid(), owner, LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31)))
                .thenReturn(Optional.of(persisted));
        var result = query.findInvoice(card.getUuid(), YearMonth.of(2027, 1));
        assertEquals(LocalDate.of(2027, 1, 10), result.paymentDate());
        assertEquals(LocalDate.of(2027, 1, 3), result.closingDate());
        assertEquals(LocalDate.of(2026, 12, 4), result.periodStart());
        assertEquals(purchase.getAmount(), result.total());
        assertEquals(new java.math.BigDecimal("0.00"), result.paidTotal());
        assertEquals(purchase.getAmount(), result.unpaidTotal());
        assertEquals(card.getUuid(), result.transactions().get(0).getCreditCardUuid());
    }

    @Test
    void findByUuid_WhenMissingOrForeign_ShouldNotReadTransactions() {
        var uuid = UUID.randomUUID();
        when(currentUser.uuid()).thenReturn(owner);
        when(repository.findByUuidAndWallet_Owner_Uuid(uuid, owner)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> query.findByUuid(uuid));
        verifyNoInteractions(transactions);
    }

    @Test
    void findAll_WhenWalletIsForeign_ShouldReturnNotFound() {
        var uuid = UUID.randomUUID();
        when(wallets.getByUuid(uuid)).thenThrow(new ResourceNotFoundException("Missing"));
        assertThrows(ResourceNotFoundException.class, () -> query.findAll(uuid));
        verifyNoInteractions(repository, transactions);
    }

    @Test
    void findInvoicesForMonth_ShouldGroupOnlyCardsWithPurchases() {
        var card = card();
        var month = TestData.month();
        month.setWallet(card.getWallet());
        month.setName("JANUARY");
        month.setYear(2027);
        var emptyCard = card();
        emptyCard.setWallet(card.getWallet());
        when(currentUser.uuid()).thenReturn(owner);
        when(months.getByUuid(month.getUuid())).thenReturn(month);
        when(repository.findAllByWallet_UuidAndWallet_Owner_UuidOrderByNameAscUuidAsc(card.getWallet().getUuid(), owner))
                .thenReturn(List.of(card, emptyCard));
        var purchase = TestData.transaction();
        purchase.setDate(LocalDate.of(2026, 12, 4));
        purchase.setCreditCard(card);
        var persisted = new br.project.mywallet.domain.model.CreditCardInvoice(card,
                card.invoice(YearMonth.of(2027, 1), List.of()));
        purchase.setCreditCardInvoice(persisted);
        when(invoiceRepository.findByCreditCard_UuidAndCreditCard_Wallet_Owner_UuidAndPaymentDateBetween(
                card.getUuid(), owner, LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31)))
                .thenReturn(Optional.of(persisted));
        var invoices = query.findInvoicesForMonth(month.getUuid());
        assertEquals(1, invoices.size());
        assertEquals(card.getUuid(), invoices.get(0).creditCardUuid());
    }

    @Test
    void findUnassignedExpenses_ShouldReturnCreditTransactionsAndRecurringWithoutCard() {
        var wallet = TestData.wallet();
        var tx = TestData.transaction();
        tx.setTransactionType(TransactionType.CREDIT);
        var rec = TestData.recurring();
        when(currentUser.uuid()).thenReturn(owner);
        when(transactions.findAllByMonth_Wallet_UuidAndMonth_Wallet_Owner_UuidAndIncomeFalseAndTransactionTypeAndCreditCardIsNullOrderByDateDescUuidAsc(
                wallet.getUuid(), owner, TransactionType.CREDIT)).thenReturn(List.of(tx));
        when(recurring.findAllByActiveTrueAndWallet_UuidAndWallet_Owner_UuidAndTransactionTypeAndCreditCardIsNullOrderByDescriptionAscUuidAsc(
                wallet.getUuid(), owner, TransactionType.CREDIT)).thenReturn(List.of(rec));

        var result = query.findUnassignedExpenses(wallet.getUuid());
        assertEquals(1, result.transactions().size());
        assertEquals(1, result.recurringTransactions().size());
        assertEquals(tx.getUuid(), result.transactions().get(0).getUuid());
        assertEquals(rec.getUuid(), result.recurringTransactions().get(0).getUuid());
    }
}
