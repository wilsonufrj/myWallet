package br.project.mywallet.application.month.usecase;

import br.project.mywallet.application.walletyear.usecase.WalletYearProvisioner;

import br.project.mywallet.application.creditcard.usecase.CreditCardInvoiceLifecycle;

import br.project.mywallet.application.wallet.usecase.WalletWriteLock;
import br.project.mywallet.application.recurringtransaction.usecase.RecurringTransactionSynchronizer;
import br.project.mywallet.infrastructure.persistence.IRecurringOccurrenceRepository;
import br.project.mywallet.presentation.exception.ConflictException;

import java.util.UUID;
import br.project.mywallet.application.dto.MonthDTO;
import br.project.mywallet.application.month.query.MonthQuery;
import br.project.mywallet.application.wallet.query.WalletQuery;
import br.project.mywallet.domain.model.Month;
import br.project.mywallet.infrastructure.mappers.MonthMapper;
import br.project.mywallet.infrastructure.persistence.IMonthRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class MonthUseCase {
    private final CreditCardInvoiceLifecycle invoiceLifecycle;
    private final WalletYearProvisioner years;
    private final IMonthRepository repository;
    private final MonthMapper mapper;
    private final MonthQuery query;
    private final WalletQuery parentQuery;
    private final WalletWriteLock locks;
    private final RecurringTransactionSynchronizer synchronizer;
    private final IRecurringOccurrenceRepository occurrences;

    public MonthUseCase(IMonthRepository repository, MonthMapper mapper, MonthQuery query, WalletQuery parentQuery,
            WalletWriteLock locks,
            RecurringTransactionSynchronizer synchronizer,
            IRecurringOccurrenceRepository occurrences,
            CreditCardInvoiceLifecycle invoiceLifecycle,
            WalletYearProvisioner years) {
        this.years = years;
        this.invoiceLifecycle = invoiceLifecycle;
        this.repository = repository;
        this.mapper = mapper;
        this.query = query;
        this.parentQuery = parentQuery;
        this.locks = locks;
        this.synchronizer = synchronizer;
        this.occurrences = occurrences;
    }

    public MonthDTO create(MonthDTO dto) {
        Month entity = mapper.toEntity(dto);
        entity.setId(null);
        if (dto.getWallet() == null || dto.getWallet().getUuid() == null) {
            throw new IllegalArgumentException("Wallet is required");
        }
        locks.forWallet(dto.getWallet().getUuid());
        entity.setWallet(parentQuery.getByUuid(dto.getWallet().getUuid()));
        entity.validate();
        requireUnique(entity, entity.getUuid());
        var year = years.attach(entity);
        repository.save(entity);
        synchronizer.populate(year.getMonths());
        return mapper.toDTO(entity);
    }

    public MonthDTO update(UUID uuid, MonthDTO dto) {
        locks.forMonthChange(uuid, dto.getWallet() == null ? null : dto.getWallet().getUuid());
        Month entity = query.getByUuid(uuid);
        if (dto.getWallet() == null || dto.getWallet().getUuid() == null) {
            throw new IllegalArgumentException("Wallet is required");
        }
        var wallet = parentQuery.getByUuid(dto.getWallet().getUuid());
        Month revision = mapper.toEntity(dto);
        revision.setWallet(wallet);
        revision.validate();
        try {
            entity.requireEmptyForPeriodChange(revision.getName(), revision.getYear(), wallet, occurrences.existsByMonth_Uuid(uuid));
        } catch (IllegalStateException ex) {
            throw new ConflictException(ex.getMessage());
        }
        requireUnique(revision, uuid);
        var year = years.move(entity, revision.getName(), revision.getYear(), wallet);
        repository.save(entity);
        synchronizer.populate(year.getMonths());
        return mapper.toDTO(entity);
    }

    private void requireUnique(Month month, UUID excludedUuid) {
        if (repository.existsByWallet_UuidAndNameAndYearAndUuidNot(
                month.getWallet().getUuid(), month.getName(), month.getYear(), excludedUuid)) {
            throw new ConflictException("A month already exists for this wallet and period");
        }
    }

    public void delete(UUID uuid) {
        locks.forMonth(uuid);
        Month month = query.getByUuid(uuid);
        month.getTransactions().forEach(br.project.mywallet.domain.model.Transaction::requireMutablePurchase);
        for (var tx : java.util.List.copyOf(month.getTransactions())) {
            tx.detachFromCreditCard();
            tx.setCreditCardInvoice(null);
        }
        if (month.getWalletYear() != null) month.getWalletYear().getMonths().remove(month);
        month.getWallet().getMonths().remove(month);
        repository.delete(month);
        repository.flush();
        invoiceLifecycle.synchronize(month.getWallet());
    }
}
