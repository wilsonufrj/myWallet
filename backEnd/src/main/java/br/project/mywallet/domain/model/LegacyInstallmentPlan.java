package br.project.mywallet.domain.model;

import br.project.mywallet.domain.enums.Status;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Existing records already contain the amount of one installment. */
public final class LegacyInstallmentPlan {
    private final Transaction source;
    private final UUID groupUuid;
    private final List<LocalDate> dates;

    public LegacyInstallmentPlan(Transaction source) {
        DomainValidation.required(source.getDate(), "Date");
        DomainValidation.required(source.getMonth(), "Month");
        DomainValidation.required(source.getInstallments(), "Installments");
        DomainValidation.required(source.getInstallmentNumber(), "Installment number");
        if (source.getInstallments() < 2 || source.getInstallments() > 120
                || source.getInstallmentNumber() < 1 || source.getInstallmentNumber() > source.getInstallments()) {
            throw new IllegalArgumentException("Legacy installment number and total must be valid and at most 120");
        }
        if (source.isInvoicePayment() || source.getRecurringOccurrence() != null || source.getRecurringCategory() != null) {
            throw new IllegalArgumentException("Generated payments and recurring transactions cannot be propagated as installments");
        }
        DomainValidation.money(source.getAmount(), "Amount");
        this.source = source;
        groupUuid = source.getInstallmentGroupUuid() == null ? UUID.randomUUID() : source.getInstallmentGroupUuid();
        int remaining = source.getInstallments() - source.getInstallmentNumber() + 1;
        if (source.getCreditCard() != null) {
            dates = source.getCreditCard().installmentDates(source.getDate(), remaining);
        } else {
            dates = new ArrayList<>();
            for (int i = 0; i < remaining; i++) {
                var period = source.getMonth().period().plusMonths(i);
                dates.add(period.atDay(Math.min(source.getDate().getDayOfMonth(), period.lengthOfMonth())));
            }
        }
        dates.forEach(date -> WalletYear.validateYear(date.getYear()));
    }

    public int firstNumber() { return source.getInstallmentNumber(); }
    public int lastNumber() { return source.getInstallments(); }
    public UUID groupUuid() { return groupUuid; }
    public LocalDate date(int number) { return dates.get(number - firstNumber()); }

    public boolean matchesUngrouped(Transaction candidate, int number) {
        return candidate.getInstallmentGroupUuid() == null
                && !candidate.isInstallmentScheduleCompleted()
                && candidate.getRecurringOccurrence() == null && candidate.getRecurringCategory() == null
                && !candidate.isInvoicePayment()
                && candidate.getMonth().getWallet().getUuid().equals(source.getMonth().getWallet().getUuid())
                && candidate.getMonth().period().equals(YearMonth.from(date(number)))
                && (candidate.getInstallmentNumber() == 1 || candidate.getInstallmentNumber() == number)
                && Objects.equals(candidate.getInstallments(), source.getInstallments())
                && Objects.equals(candidate.getDescription(), source.getDescription())
                && candidate.getAmount().compareTo(source.getAmount()) == 0
                && Objects.equals(candidate.getIncome(), source.getIncome())
                && candidate.getBank() == source.getBank()
                && candidate.getPaymentMethod() == source.getPaymentMethod()
                && candidate.getTransactionType() == source.getTransactionType()
                && Objects.equals(candidate.getResponsiblePerson(), source.getResponsiblePerson())
                && Objects.equals(cardUuid(candidate), cardUuid(source));
    }

    private UUID cardUuid(Transaction transaction) {
        return transaction.getCreditCard() == null ? null : transaction.getCreditCard().getUuid();
    }

    public void associate(Transaction transaction, int number) {
        transaction.setInstallmentGroupUuid(groupUuid);
        transaction.setInstallmentNumber(number);
        transaction.completeInstallmentSchedule();
    }

    public Transaction createInstallment(int number, Month month) {
        if (!source.getMonth().getWallet().getUuid().equals(month.getWallet().getUuid())
                || !month.period().equals(YearMonth.from(date(number)))) {
            throw new IllegalArgumentException("Installment must belong to the planned wallet and month");
        }
        Transaction transaction = new Transaction(null, date(number), source.getDescription(), source.getAmount(),
                source.getInstallments(), source.getIncome(), source.getBank(), source.getPaymentMethod(),
                Status.UNPAID, source.getResponsiblePerson(), month, source.getTransactionType());
        transaction.setCreditCard(source.getCreditCard());
        associate(transaction, number);
        return transaction;
    }
}
