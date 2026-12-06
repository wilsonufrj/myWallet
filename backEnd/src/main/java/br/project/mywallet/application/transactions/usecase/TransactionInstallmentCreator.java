package br.project.mywallet.application.transactions.usecase;

import br.project.mywallet.application.recurringtransaction.usecase.RecurringTransactionSynchronizer;
import br.project.mywallet.application.walletyear.usecase.WalletYearProvisioner;
import br.project.mywallet.domain.model.Month;
import br.project.mywallet.domain.model.Transaction;
import br.project.mywallet.domain.model.TransactionInstallmentPlan;
import br.project.mywallet.infrastructure.persistence.IMonthRepository;
import br.project.mywallet.infrastructure.persistence.ITransactionRepository;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Called after resolving the owned source month and acquiring its wallet write lock. */
@Component
@Transactional(propagation = Propagation.MANDATORY)
public class TransactionInstallmentCreator {
    private final IMonthRepository months;
    private final ITransactionRepository transactions;
    private final WalletYearProvisioner years;
    private final RecurringTransactionSynchronizer recurring;

    public TransactionInstallmentCreator(IMonthRepository months, ITransactionRepository transactions,
            WalletYearProvisioner years, RecurringTransactionSynchronizer recurring) {
        this.months = months;
        this.transactions = transactions;
        this.years = years;
        this.recurring = recurring;
    }

    public Transaction create(Transaction source) {
        var plan = new TransactionInstallmentPlan(source);
        var wallet = source.getMonth().getWallet();
        var resolved = new HashMap<YearMonth, Month>();
        resolved.put(source.getMonth().period(), source.getMonth());
        for (var date : plan.dates()) {
            var period = YearMonth.from(date);
            if (resolved.containsKey(period)) continue;
            var month = months.findByWallet_UuidAndNameAndYear(wallet.getUuid(), period.getMonth().name(), period.getYear());
            if (month.isPresent()) {
                resolved.put(period, month.get());
            } else {
                var year = years.ensureYear(wallet, period.getYear());
                recurring.populate(year.getMonths());
                year.getMonths().forEach(candidate -> resolved.put(candidate.period(), candidate));
            }
        }
        List<Transaction> created = new ArrayList<>();
        var dates = plan.dates();
        for (int i = 0; i < dates.size(); i++) {
            Transaction transaction = plan.createInstallment(i, resolved.get(YearMonth.from(dates.get(i))));
            transaction.validate();
            transaction.attachToCreditCard();
            transaction.getMonth().getTransactions().add(transaction);
            transactions.save(transaction);
            created.add(transaction);
        }
        return created.get(0);
    }
}
