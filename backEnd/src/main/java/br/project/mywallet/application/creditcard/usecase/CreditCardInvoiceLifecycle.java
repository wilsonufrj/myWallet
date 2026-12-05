package br.project.mywallet.application.creditcard.usecase;

import br.project.mywallet.application.walletyear.usecase.WalletYearProvisioner;

import br.project.mywallet.application.month.query.FinancialCalendar;
import br.project.mywallet.domain.enums.*;
import br.project.mywallet.domain.model.*;
import br.project.mywallet.infrastructure.persistence.*;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Reconcile invoices only after acquiring the wallet write lock. Never called from a query. */
@Component
@Transactional(propagation = Propagation.MANDATORY)
public class CreditCardInvoiceLifecycle {
    private final ICreditCardRepository cards;
    private final ICreditCardInvoiceRepository invoices;
    private final IMonthRepository months;
    private final ITransactionRepository transactions;
    private final FinancialCalendar calendar;
    private final WalletYearProvisioner years;

    public CreditCardInvoiceLifecycle(ICreditCardRepository cards, ICreditCardInvoiceRepository invoices,
            IMonthRepository months, ITransactionRepository transactions, FinancialCalendar calendar,
            WalletYearProvisioner years) {
        this.years = years;
        this.cards = cards;
        this.invoices = invoices;
        this.months = months;
        this.transactions = transactions;
        this.calendar = calendar;
    }

    public void synchronize(Wallet wallet) {
        List<CreditCardInvoice> cycles = new ArrayList<>(invoices.findAllByCreditCard_Wallet_Uuid(wallet.getUuid()));
        for (CreditCard card : cards.findAllByWallet_UuidAndWallet_Owner_UuidOrderByNameAscUuidAsc(
                wallet.getUuid(), wallet.getOwner().getUuid())) {
            for (Transaction purchase : List.copyOf(card.getTransactions())) {
                if (purchase.getCreditCardInvoice() != null) continue;
                CreditCardInvoice cycle = cycles.stream()
                        .filter(i -> i.getCreditCardUuid().equals(card.getUuid()) && i.contains(purchase.getDate()))
                        .findFirst().orElseGet(() -> {
                            YearMonth paymentMonth = YearMonth.from(card.paymentDateForPurchase(purchase.getDate()));
                            CreditCardInvoice created = new CreditCardInvoice(card, card.invoice(paymentMonth, List.of()));
                            invoices.save(created);
                            cycles.add(created);
                            return created;
                        });
                cycle.requireMutable();
                purchase.setCreditCardInvoice(cycle);
                purchase.setStatus(Status.PAID);
            }
        }
        for (CreditCardInvoice cycle : cycles) {
            cycle.close(calendar.today());
            if (cycle.getStatus() == InvoiceStatus.PAID || cycle.getStatus() == InvoiceStatus.OPEN) continue;
            Transaction payment = cycle.getPaymentTransaction();
            if (cycle.getTransactions().isEmpty()) {
                if (payment != null) {
                    cycle.attachPayment(null);
                    invoices.flush();
                    payment.setPaymentInvoice(null);
                    payment.getMonth().getTransactions().remove(payment);
                    transactions.delete(payment);
                }
                continue;
            }
            if (payment == null) {
                Month month = paymentMonth(wallet, YearMonth.from(cycle.getPaymentDate()));
                payment = cycle.createPayment(month);
                transactions.save(payment);
                month.getTransactions().add(payment);
                cycle.attachPayment(payment);
            } else {
                payment.setAmount(cycle.getTotal());
            }
        }
    }

    private Month paymentMonth(Wallet wallet, YearMonth period) {
        return months.findByWallet_UuidAndNameAndYear(wallet.getUuid(), period.getMonth().name(), period.getYear())
                .orElseGet(() -> {
                    var year = years.ensureYear(wallet, period.getYear());
                    Month created = year.getMonths().stream().filter(m -> m.period().equals(period)).findFirst().orElseThrow();
                    // Posting an invoice must not create additional future recurring debts or require available credit.
                    return created;
                });
    }
}
