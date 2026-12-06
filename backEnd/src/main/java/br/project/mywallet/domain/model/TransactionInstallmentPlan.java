package br.project.mywallet.domain.model;

import br.project.mywallet.domain.enums.Status;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** The input amount is the purchase total; generated amounts preserve every cent. */
public final class TransactionInstallmentPlan {
    private final Transaction source;
    private final List<BigDecimal> amounts;
    private final List<LocalDate> dates;
    private final UUID groupUuid = UUID.randomUUID();

    public TransactionInstallmentPlan(Transaction source) {
        source.requireMutablePurchase();
        source.requireCreditCardForExpense();
        source.validate();
        if (source.getRecurringOccurrence() != null || source.getRecurringCategory() != null) {
            throw new IllegalArgumentException("Recurring transactions cannot be split into installments");
        }
        if (!YearMonth.from(source.getDate()).equals(source.getMonth().period())) {
            throw new IllegalArgumentException("Installment date must be within its month");
        }
        this.source = source;
        amounts = CreditCard.splitAmount(source.getAmount(), source.getInstallments());
        if (source.getCreditCard() != null) {
            dates = source.getCreditCard().installmentDates(source.getDate(), source.getInstallments());
        } else {
            dates = new ArrayList<>();
            for (int i = 0; i < source.getInstallments(); i++) {
                dates.add(source.getDate().plusMonths(i));
            }
        }
        dates.forEach(date -> WalletYear.validateYear(date.getYear()));
    }

    public List<LocalDate> dates() {
        return List.copyOf(dates);
    }

    public Transaction createInstallment(int index, Month month) {
        if (!source.getMonth().getWallet().getUuid().equals(month.getWallet().getUuid())
                || !YearMonth.from(dates.get(index)).equals(month.period())) {
            throw new IllegalArgumentException("Installment must belong to the planned wallet and month");
        }
        Transaction transaction = new Transaction(null, dates.get(index), source.getDescription(), amounts.get(index),
                source.getInstallments(), source.getIncome(), source.getBank(), source.getPaymentMethod(),
                index == 0 ? source.getStatus() : Status.UNPAID, source.getResponsiblePerson(), month,
                source.getTransactionType());
        transaction.setInstallmentNumber(index + 1);
        transaction.setInstallmentGroupUuid(groupUuid);
        transaction.setCreditCard(source.getCreditCard());
        transaction.completeInstallmentSchedule();
        return transaction;
    }
}
