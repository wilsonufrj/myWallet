package br.project.mywallet.application.walletyear.usecase;

import br.project.mywallet.domain.model.Month;
import br.project.mywallet.domain.model.Wallet;
import br.project.mywallet.domain.model.WalletYear;
import br.project.mywallet.infrastructure.persistence.IWalletYearRepository;
import br.project.mywallet.infrastructure.persistence.IMonthRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Called within a financial write transaction, after locking the wallet. */
@Component
@Transactional(propagation = Propagation.MANDATORY)
public class WalletYearProvisioner {
    private final IWalletYearRepository repository;
    private final IMonthRepository months;

    public WalletYearProvisioner(IWalletYearRepository repository, IMonthRepository months) {
        this.repository = repository;
        this.months = months;
    }

    public WalletYear ensureYear(Wallet wallet, Integer value) {
        WalletYear year = findOrCreate(wallet, value);
        year.fillMonths();
        persistNewMonths(year);
        return year;
    }

    public WalletYear attach(Month month) {
        return move(month, month.getName(), month.getYear(), month.getWallet());
    }

    public WalletYear move(Month month, String name, Integer value, Wallet wallet) {
        WalletYear year = findOrCreate(wallet, value);
        WalletYear previous = month.getWalletYear();
        if (previous != null && previous != year) {
            previous.getMonths().remove(month);
            if (previous.getWallet() != wallet) previous.getWallet().getMonths().remove(month);
        }
        month.setWallet(wallet);
        month.setName(name);
        month.setYear(value);
        month.validate();
        year.addMonth(month);
        if (month.getId() == null) months.save(month);
        // Release the old period before completing missing slots in the target year.
        else months.flush();
        year.fillMonths();
        persistNewMonths(year);
        return year;
    }

    private WalletYear findOrCreate(Wallet wallet, Integer value) {
        return repository.findByWallet_UuidAndYear(wallet.getUuid(), value)
                .orElseGet(() -> repository.save(wallet.addYear(value)));
    }

    private void persistNewMonths(WalletYear year) {
        year.getMonths().stream().filter(month -> month.getId() == null).forEach(months::save);
    }
}
