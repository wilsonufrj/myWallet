package br.project.mywallet.application.creditcard.usecase;

import br.project.mywallet.application.auth.CurrentUser;
import br.project.mywallet.application.creditcard.query.CreditCardQuery;
import br.project.mywallet.application.dto.AssignCreditCardExpensesRequest;
import br.project.mywallet.application.dto.CreditCardDTO;
import br.project.mywallet.application.dto.CreditCardExpenseRequest;
import br.project.mywallet.application.dto.TransactionDTO;
import br.project.mywallet.application.dto.WalletDTO;
import br.project.mywallet.application.month.query.FinancialCalendar;
import br.project.mywallet.application.recurringtransaction.usecase.RecurringTransactionSynchronizer;
import br.project.mywallet.application.wallet.usecase.WalletWriteLock;
import br.project.mywallet.domain.enums.Bank;
import br.project.mywallet.domain.enums.PaymentMethod;
import br.project.mywallet.domain.enums.Status;
import br.project.mywallet.domain.enums.TransactionType;
import br.project.mywallet.domain.model.CreditCard;
import br.project.mywallet.domain.model.Month;
import br.project.mywallet.domain.model.RecurringOccurrence;
import br.project.mywallet.domain.model.Transaction;
import br.project.mywallet.infrastructure.mappers.CreditCardMapper;
import br.project.mywallet.infrastructure.mappers.TransactionMapper;
import br.project.mywallet.infrastructure.persistence.ICreditCardRepository;
import br.project.mywallet.infrastructure.persistence.IMonthRepository;
import br.project.mywallet.infrastructure.persistence.IRecurringOccurrenceRepository;
import br.project.mywallet.infrastructure.persistence.IRecurringTransactionRepository;
import br.project.mywallet.infrastructure.persistence.ITransactionRepository;
import br.project.mywallet.presentation.exception.ConflictException;
import br.project.mywallet.presentation.exception.ResourceNotFoundException;
import br.project.mywallet.support.MapperConfig;
import br.project.mywallet.support.TestData;
import java.math.BigDecimal;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@SpringJUnitConfig(MapperConfig.class)
@ExtendWith(MockitoExtension.class)
class CreditCardUseCaseTest {
    @Mock ICreditCardRepository repository;
    @Mock WalletWriteLock locks;
    @Mock CreditCardQuery query;
    @Mock ITransactionRepository transactions;
    @Mock IRecurringTransactionRepository recurring;
    @Mock IRecurringOccurrenceRepository occurrences;
    @Mock IMonthRepository months;
    @Mock RecurringTransactionSynchronizer synchronizer;
    @Mock CurrentUser currentUser;
    @Mock FinancialCalendar calendar;
    @Mock br.project.mywallet.application.walletyear.usecase.WalletYearProvisioner years;
    @Autowired CreditCardMapper mapper;
    @Autowired TransactionMapper transactionMapper;
    CreditCardUseCase useCase;

    @BeforeEach
    void setUp() {
        lenient().when(years.ensureYear(any(), any())).thenAnswer(call -> {
            var year = new br.project.mywallet.domain.model.WalletYear(call.getArgument(0), call.getArgument(1));
            year.fillMonths();
            return year;
        });
        useCase = new CreditCardUseCase(repository, mapper, locks, query, transactions, recurring,
                occurrences, months, synchronizer, transactionMapper, currentUser, calendar, org.mockito.Mockito.mock(br.project.mywallet.application.creditcard.usecase.CreditCardInvoiceLifecycle.class), years);
    }

    private CreditCardDTO dto() {
        var dto = new CreditCardDTO();
        dto.setUuid(UUID.randomUUID());
        dto.setName("My card");
        dto.setBank(Bank.NUBANK);
        dto.setPaymentDay(10);
        dto.setCreditLimit(new BigDecimal("1000.00"));
        var wallet = new WalletDTO();
        wallet.setUuid(UUID.randomUUID());
        dto.setWallet(wallet);
        return dto;
    }

    private CreditCard persistedCard() {
        var card = new CreditCard();
        card.setWallet(TestData.wallet());
        card.setName("My card");
        card.setBank(Bank.NUBANK);
        card.setPaymentDay(10);
        card.setCreditLimit(new BigDecimal("1000.00"));
        return card;
    }

    @Test
    void create_ShouldResolveOwnedWalletGenerateIdentityAndIgnoreNestedTransactions() {
        var dto = dto();
        dto.setTransactions(List.of(new TransactionDTO()));
        dto.setClosingDaysBeforePayment(99);
        var wallet = TestData.wallet();
        when(locks.forWallet(dto.getWallet().getUuid())).thenReturn(wallet);
        when(repository.save(any())).thenAnswer(inv -> {
            var card = (CreditCard) inv.getArgument(0);
            assertNull(card.getId());
            assertSame(wallet, card.getWallet());
            return card;
        });
        var result = useCase.create(dto);
        assertNotEquals(dto.getUuid(), result.getUuid());
        assertNotNull(result.getUuid());
        assertTrue(result.getTransactions().isEmpty());
        assertEquals("My card", result.getName());
        assertEquals(10, result.getPaymentDay());
        assertEquals(7, result.getClosingDaysBeforePayment());
        assertEquals(new BigDecimal("1000.00"), result.getCreditLimit());
        assertEquals(new BigDecimal("1000.00"), result.getAvailableLimit());
        assertEquals(new BigDecimal("0.00"), result.getUsedLimit());
    }

    @Test
    void create_WhenWalletIsMissingOrForeign_ShouldReturnNotFoundWithoutSaving() {
        var dto = dto();
        when(locks.forWallet(dto.getWallet().getUuid())).thenThrow(new ResourceNotFoundException("Missing"));
        assertThrows(ResourceNotFoundException.class, () -> useCase.create(dto));
        verifyNoInteractions(repository);
    }

    @Test
    void create_WhenInvalid_ShouldNotSave() {
        var dto = dto();
        when(locks.forWallet(dto.getWallet().getUuid())).thenReturn(TestData.wallet());
        dto.setPaymentDay(32);
        assertThrows(IllegalArgumentException.class, () -> useCase.create(dto));
        verifyNoInteractions(repository);
    }

    @Test
    void create_WhenWalletNotProvided_ShouldReject() {
        var dto = dto();
        dto.setWallet(null);
        assertThrows(IllegalArgumentException.class, () -> useCase.create(dto));
        verifyNoInteractions(repository, locks);
    }

    @Test
    void update_ShouldUpdateFieldsWhenNoLinkedRecordsAndBlockBankChangeWhenLinked() {
        var card = persistedCard();
        var uuid = card.getUuid();
        var updateDto = dto();
        updateDto.setName("Updated");
        updateDto.setBank(Bank.ITAU);
        updateDto.setPaymentDay(15);
        updateDto.setCreditLimit(new BigDecimal("2000.00"));
        when(query.getByUuid(uuid)).thenReturn(card);
        when(transactions.existsByCreditCard_Uuid(uuid)).thenReturn(false);
        when(recurring.existsByCreditCard_Uuid(uuid)).thenReturn(false);
        when(repository.save(card)).thenReturn(card);

        var updated = useCase.update(uuid, updateDto);
        assertEquals("Updated", updated.getName());
        assertEquals(Bank.ITAU, updated.getBank());
        assertEquals(15, updated.getPaymentDay());
        assertEquals(new BigDecimal("2000.00"), updated.getCreditLimit());

        when(transactions.existsByCreditCard_Uuid(uuid)).thenReturn(true);
        updateDto.setBank(Bank.PICPAY);
        assertThrows(ConflictException.class, () -> useCase.update(uuid, updateDto));
    }

    @Test
    void delete_ShouldDeleteWhenUnusedAndThrowConflictWhenLinked() {
        var card = persistedCard();
        var uuid = card.getUuid();
        when(query.getByUuid(uuid)).thenReturn(card);
        when(transactions.existsByCreditCard_Uuid(uuid)).thenReturn(false);
        when(recurring.existsByCreditCard_Uuid(uuid)).thenReturn(false);

        useCase.delete(uuid);
        verify(repository).delete(card);

        when(transactions.existsByCreditCard_Uuid(uuid)).thenReturn(true);
        assertThrows(ConflictException.class, () -> useCase.delete(uuid));
    }

    @Test
    void updateLimit_ShouldLockBeforeReadingAndPreserveIdentity() {
        var card = new CreditCard();
        card.setCreditLimit(new BigDecimal("100.00"));
        var uuid = card.getUuid();
        when(query.getByUuid(uuid)).thenReturn(card);
        when(repository.save(card)).thenReturn(card);
        var result = useCase.updateLimit(uuid, new BigDecimal("200.00"));
        assertEquals(uuid, result.getUuid());
        assertEquals(new BigDecimal("200.00"), result.getCreditLimit());
        var order = inOrder(locks, query, repository);
        order.verify(locks).forCreditCard(uuid);
        order.verify(query).getByUuid(uuid);
        order.verify(repository).save(card);
    }

    @Test
    void updateLimit_WhenMissingOrForeign_ShouldNotSave() {
        var uuid = UUID.randomUUID();
        doThrow(new ResourceNotFoundException("Missing")).when(locks).forCreditCard(uuid);
        assertThrows(ResourceNotFoundException.class,
                () -> useCase.updateLimit(uuid, new BigDecimal("200.00")));
        verifyNoInteractions(query, repository);
    }

    @Test
    void createExpense_ShouldSplitInstallmentsAutoCreateMonthsAndValidateTotalLimit() {
        var card = persistedCard();
        var uuid = card.getUuid();
        when(query.getByUuid(uuid)).thenReturn(card);
        when(months.findByWallet_UuidAndNameAndYear(any(), any(), any())).thenReturn(Optional.empty());
        when(transactions.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));

        var req = new CreditCardExpenseRequest(
                LocalDate.of(2026, 12, 10),
                "Notebook",
                new BigDecimal("300.00"),
                3,
                "Wilson",
                Status.UNPAID);

        var created = useCase.createExpense(uuid, req);
        assertEquals(3, created.size());
        assertEquals(1, created.get(0).getInstallmentNumber());
        assertEquals(2, created.get(1).getInstallmentNumber());
        assertEquals(3, created.get(2).getInstallmentNumber());
        assertNotNull(created.get(0).getInstallmentGroupUuid());
        assertEquals(created.get(0).getInstallmentGroupUuid(), created.get(2).getInstallmentGroupUuid());
        assertEquals(new BigDecimal("300.00"), card.getUsedLimit());
        assertEquals(new BigDecimal("700.00"), card.getAvailableLimit());
        verify(years, times(3)).ensureYear(any(), any());
        verify(synchronizer, times(3)).populate(anyList());

        var overLimitReq = new CreditCardExpenseRequest(
                LocalDate.of(2026, 12, 11),
                "Too Expensive",
                new BigDecimal("800.00"),
                2,
                "Wilson",
                Status.UNPAID);
        assertThrows(IllegalArgumentException.class, () -> useCase.createExpense(uuid, overLimitReq));
    }

    @Test
    void deleteInstallmentGroup_ShouldDeleteAllTransactionsInGroup() {
        var card = persistedCard();
        var groupUuid = UUID.randomUUID();
        var ownerUuid = UUID.randomUUID();
        var tx1 = TestData.transaction();
        tx1.setCreditCard(card);
        tx1.attachToCreditCard();
        tx1.setInstallmentGroupUuid(groupUuid);
        when(query.getByUuid(card.getUuid())).thenReturn(card);
        when(currentUser.uuid()).thenReturn(ownerUuid);
        when(transactions.findAllByCreditCard_UuidAndInstallmentGroupUuidAndMonth_Wallet_Owner_UuidOrderByInstallmentNumberAsc(
                card.getUuid(), groupUuid, ownerUuid)).thenReturn(List.of(tx1));

        useCase.deleteInstallmentGroup(card.getUuid(), groupUuid);
        assertTrue(card.getTransactions().isEmpty());
        verify(transactions).delete(tx1);
    }

    @Test
    void assignExpenses_ShouldAssignExistingCreditTransactionAndRecurringRuleToCard() {
        var rec = TestData.recurring();
        rec.setBank(Bank.ITAU);
        var card = persistedCard();
        card.setWallet(rec.getWallet());
        var ownerUuid = UUID.randomUUID();
        var month = new Month("DECEMBER", 2026, card.getWallet(), new java.util.ArrayList<>());
        var tx = TestData.transaction();
        tx.setMonth(month);
        tx.setTransactionType(TransactionType.CREDIT);
        tx.setBank(Bank.ITAU);
        tx.setPaymentMethod(PaymentMethod.PIX);

        var recTx = rec.generate(month);
        recTx.setStatus(Status.PAID);
        var occ = new RecurringOccurrence(rec, month, recTx);

        when(query.getByUuid(card.getUuid())).thenReturn(card);
        when(currentUser.uuid()).thenReturn(ownerUuid);
        when(calendar.currentMonth()).thenReturn(YearMonth.of(2026, 12));
        when(months.findByWallet_UuidAndNameAndYear(card.getWallet().getUuid(), "DECEMBER", 2026))
                .thenReturn(Optional.of(month));
        when(recurring.findByUuidAndActiveTrueAndWallet_Owner_Uuid(rec.getUuid(), ownerUuid))
                .thenReturn(Optional.of(rec));
        when(occurrences.findAllByRecurringTransaction_Uuid(rec.getUuid())).thenReturn(List.of(occ));
        when(transactions.findByUuidAndMonth_Wallet_Owner_Uuid(tx.getUuid(), ownerUuid))
                .thenReturn(Optional.of(tx));
        when(transactions.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));

        var result = useCase.assignExpenses(
                card.getUuid(),
                new AssignCreditCardExpensesRequest(List.of(tx.getUuid()), List.of(rec.getUuid())));

        assertSame(card, tx.getCreditCard());
        assertEquals(Bank.NUBANK, tx.getBank());
        assertEquals(PaymentMethod.CARD, tx.getPaymentMethod());
        assertSame(card, rec.getCreditCard());
        assertEquals(Bank.NUBANK, rec.getBank());
        assertSame(card, recTx.getCreditCard());
        assertEquals(Status.PAID, recTx.getStatus());
        assertEquals(new BigDecimal("160.00"), result.getUsedLimit());
        verify(synchronizer).synchronize(rec);
    }
}
