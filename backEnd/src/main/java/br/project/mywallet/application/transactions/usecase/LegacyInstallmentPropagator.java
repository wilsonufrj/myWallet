package br.project.mywallet.application.transactions.usecase;

import br.project.mywallet.application.recurringtransaction.usecase.RecurringTransactionSynchronizer;
import br.project.mywallet.application.walletyear.usecase.WalletYearProvisioner;
import br.project.mywallet.domain.model.LegacyInstallmentPlan;
import br.project.mywallet.domain.model.Month;
import br.project.mywallet.domain.model.Transaction;
import br.project.mywallet.domain.model.Wallet;
import br.project.mywallet.infrastructure.persistence.IMonthRepository;
import br.project.mywallet.infrastructure.persistence.ITransactionRepository;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@Transactional(propagation = Propagation.MANDATORY)
public class LegacyInstallmentPropagator {
    private final ITransactionRepository transactions;
    private final IMonthRepository months;
    private final WalletYearProvisioner years;
    private final RecurringTransactionSynchronizer recurring;

    public LegacyInstallmentPropagator(ITransactionRepository transactions, IMonthRepository months,
            WalletYearProvisioner years, RecurringTransactionSynchronizer recurring) {
        this.transactions = transactions;
        this.months = months;
        this.years = years;
        this.recurring = recurring;
    }

    public void populate(Wallet wallet) {
        List<Transaction> existing = new ArrayList<>(transactions
                .findAllByMonth_Wallet_UuidAndInstallmentsGreaterThanOrderByDateAscInstallmentNumberAscUuidAsc(wallet.getUuid(), 1));
        for (Transaction candidate : List.copyOf(existing)) {
            if (candidate.isInstallmentScheduleCompleted()) continue;
            Transaction source = candidate.getInstallmentGroupUuid() == null ? candidate : existing.stream()
                    .filter(tx -> candidate.getInstallmentGroupUuid().equals(tx.getInstallmentGroupUuid()))
                    .min(Comparator.comparing(Transaction::getInstallmentNumber)).orElseThrow();
            var plan = new LegacyInstallmentPlan(source);
            boolean ungrouped = source.getInstallmentGroupUuid() == null;
            for (int number = plan.firstNumber(); number <= plan.lastNumber(); number++) {
                int installmentNumber = number;
                var present = existing.stream().filter(tx -> plan.groupUuid().equals(tx.getInstallmentGroupUuid())
                        && tx.getInstallmentNumber() == installmentNumber).findFirst();
                if (number == plan.firstNumber()) present = java.util.Optional.of(source);
                if (present.isEmpty() && ungrouped) {
                    present = existing.stream().filter(tx -> plan.matchesUngrouped(tx, installmentNumber)).findFirst();
                }
                if (present.isPresent()) {
                    plan.associate(present.get(), number);
                } else {
                    Month month = findOrCreateMonth(wallet, YearMonth.from(plan.date(number)));
                    Transaction created = plan.createInstallment(number, month);
                    created.validate();
                    created.attachToCreditCard();
                    month.getTransactions().add(created);
                    transactions.save(created);
                    existing.add(created);
                }
            }
        }
    }

    private Month findOrCreateMonth(Wallet wallet, YearMonth period) {
        return months.findByWallet_UuidAndNameAndYear(wallet.getUuid(), period.getMonth().name(), period.getYear())
                .orElseGet(() -> {
                    var year = years.ensureYear(wallet, period.getYear());
                    recurring.populate(year.getMonths());
                    return year.getMonths().stream().filter(month -> month.period().equals(period)).findFirst().orElseThrow();
                });
    }
}
