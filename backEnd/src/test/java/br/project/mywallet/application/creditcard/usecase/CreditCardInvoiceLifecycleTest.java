package br.project.mywallet.application.creditcard.usecase;

import br.project.mywallet.application.month.query.FinancialCalendar;
import br.project.mywallet.domain.enums.*;
import br.project.mywallet.domain.model.*;
import br.project.mywallet.infrastructure.persistence.*;
import br.project.mywallet.presentation.exception.ConflictException;
import br.project.mywallet.support.TestData;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CreditCardInvoiceLifecycleTest {
    @Mock ICreditCardRepository cards;
    @Mock ICreditCardInvoiceRepository invoices;
    @Mock IMonthRepository months;
    @Mock ITransactionRepository transactions;
    @Mock FinancialCalendar calendar;
    @Mock br.project.mywallet.application.walletyear.usecase.WalletYearProvisioner years;
    CreditCardInvoiceLifecycle lifecycle;
    Wallet wallet;
    CreditCard card;
    Transaction purchase;
    List<CreditCardInvoice> stored;

    @BeforeEach
    void setUp() {
        lifecycle = new CreditCardInvoiceLifecycle(cards, invoices, months, transactions, calendar, years);
        lenient().when(years.ensureYear(any(), any())).thenAnswer(call -> {
            var year = new WalletYear(call.getArgument(0), call.getArgument(1));
            year.fillMonths();
            return year;
        });
        wallet = TestData.wallet();
        card = new CreditCard();
        card.setName("Personal");
        card.setWallet(wallet);
        card.setBank(Bank.NUBANK);
        card.setPaymentDay(10);
        card.setCreditLimit(new BigDecimal("500.00"));
        purchase = TestData.transaction();
        purchase.getMonth().setWallet(wallet);
        purchase.setDate(LocalDate.of(2026, 12, 4));
        purchase.setCreditCard(card);
        purchase.setPaymentMethod(PaymentMethod.CARD);
        purchase.setTransactionType(TransactionType.CREDIT);
        purchase.attachToCreditCard();
        stored = new ArrayList<>();
        when(cards.findAllByWallet_UuidAndWallet_Owner_UuidOrderByNameAscUuidAsc(wallet.getUuid(), wallet.getOwner().getUuid()))
                .thenReturn(List.of(card));
        when(invoices.findAllByCreditCard_Wallet_Uuid(wallet.getUuid())).thenAnswer(inv -> new ArrayList<>(stored));
        when(invoices.save(any())).thenAnswer(inv -> { stored.add(inv.getArgument(0)); return inv.getArgument(0); });
    }

    @Test
    void synchronize_OnClosingDay_ShouldKeepPurchasePaidAndInvoiceOpenWithoutPayment() {
        when(calendar.today()).thenReturn(LocalDate.of(2027, 1, 3));
        lifecycle.synchronize(wallet);
        assertEquals(Status.PAID, purchase.getStatus());
        assertEquals(InvoiceStatus.OPEN, stored.get(0).getStatus());
        assertNull(stored.get(0).getPaymentTransaction());
        assertEquals(new BigDecimal("120.00"), card.getUsedLimit());
        assertEquals(new BigDecimal("0.00"), stored.get(0).getPaidTotal());
        verifyNoInteractions(months, transactions);
    }

    @Test
    void synchronize_AfterClosing_ShouldCreateOnePaymentAndRecalculateUntilPaid() {
        when(calendar.today()).thenReturn(LocalDate.of(2027, 1, 4));
        lifecycle.synchronize(wallet);
        var invoice = stored.get(0);
        var payment = invoice.getPaymentTransaction();
        assertNotNull(payment);
        assertEquals(InvoiceStatus.CLOSED, invoice.getStatus());
        assertEquals(Status.UNPAID, payment.getStatus());
        assertEquals(YearMonth.of(2027, 1), payment.getMonth().period());
        assertEquals(LocalDate.of(2027, 1, 10), payment.getDate());
        assertNull(payment.getCreditCard());
        assertTrue(payment.isInvoicePayment());
        assertEquals(TransactionType.DEBIT, payment.getTransactionType());
        purchase.setAmount(new BigDecimal("100.00"));
        lifecycle.synchronize(wallet);
        assertSame(payment, invoice.getPaymentTransaction());
        assertEquals(new BigDecimal("100.00"), payment.getAmount());
        verify(transactions, times(1)).save(any());
        invoice.changePaymentStatus(Status.PAID);
        assertEquals(new BigDecimal("0.00"), card.getUsedLimit());
        assertEquals(new BigDecimal("100.00"), invoice.getPaidTotal());
        assertThrows(ConflictException.class, purchase::requireMutablePurchase);
        assertThrows(ConflictException.class, payment::requireMutablePurchase);
        assertThrows(IllegalArgumentException.class, () -> payment.copyTo(TestData.month()));
        invoice.changePaymentStatus(Status.PAID);
        invoice.changePaymentStatus(Status.UNPAID);
        assertEquals(new BigDecimal("100.00"), card.getUsedLimit());
        assertDoesNotThrow(purchase::requireMutablePurchase);
    }

    @Test
    void synchronize_WhenLastPurchaseIsDeleted_ShouldRemovePendingPayment() {
        when(calendar.today()).thenReturn(LocalDate.of(2027, 1, 4));
        lifecycle.synchronize(wallet);
        var invoice = stored.get(0);
        var payment = invoice.getPaymentTransaction();
        purchase.setCreditCardInvoice(null);
        purchase.detachFromCreditCard();
        lifecycle.synchronize(wallet);
        assertNull(invoice.getPaymentTransaction());
        assertEquals(new BigDecimal("0.00"), invoice.getTotal());
        assertFalse(payment.getMonth().getTransactions().contains(payment));
        verify(transactions).delete(payment);
    }

    @Test
    void synchronize_WhenPurchaseTargetsPaidInvoice_ShouldReject() {
        when(calendar.today()).thenReturn(LocalDate.of(2027, 1, 4));
        lifecycle.synchronize(wallet);
        stored.get(0).changePaymentStatus(Status.PAID);
        var extra = TestData.transaction();
        extra.setCreditCard(card);
        extra.setDate(purchase.getDate());
        extra.attachToCreditCard();
        assertThrows(ConflictException.class, () -> lifecycle.synchronize(wallet));
    }
}
