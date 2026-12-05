package br.project.mywallet.application.recurringtransaction.usecase;

import br.project.mywallet.application.walletyear.usecase.WalletYearProvisioner;

import br.project.mywallet.application.creditcard.usecase.CreditCardInvoiceLifecycle;

import br.project.mywallet.application.creditcard.query.CreditCardQuery;
import br.project.mywallet.application.dto.RecurringTransactionDTO;
import br.project.mywallet.application.month.query.FinancialCalendar;
import br.project.mywallet.application.recurringtransaction.query.RecurringTransactionQuery;
import br.project.mywallet.application.wallet.usecase.WalletWriteLock;
import br.project.mywallet.domain.enums.PaymentMethod;
import br.project.mywallet.domain.model.RecurringOccurrence;
import br.project.mywallet.domain.model.RecurringTransaction;
import br.project.mywallet.domain.model.Transaction;
import br.project.mywallet.domain.model.Wallet;
import br.project.mywallet.infrastructure.mappers.RecurringTransactionMapper;
import br.project.mywallet.infrastructure.persistence.IMonthRepository;
import br.project.mywallet.infrastructure.persistence.IRecurringOccurrenceRepository;
import br.project.mywallet.infrastructure.persistence.IRecurringTransactionRepository;
import br.project.mywallet.infrastructure.persistence.ITransactionRepository;
import java.time.YearMonth;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class RecurringTransactionUseCase {
    private final CreditCardInvoiceLifecycle invoiceLifecycle;
    private final IRecurringTransactionRepository repository;
    private final RecurringTransactionMapper mapper;
    private final RecurringTransactionQuery query;
    private final WalletWriteLock locks;
    private final RecurringTransactionSynchronizer synchronizer;
    private final CreditCardQuery cards;
    private final IMonthRepository months;
    private final FinancialCalendar calendar;
    private final WalletYearProvisioner years;
    private final IRecurringOccurrenceRepository occurrences;
    private final ITransactionRepository transactions;

    public RecurringTransactionUseCase(IRecurringTransactionRepository repository, RecurringTransactionMapper mapper,
            RecurringTransactionQuery query, WalletWriteLock locks, RecurringTransactionSynchronizer synchronizer,
            CreditCardQuery cards, IMonthRepository months, FinancialCalendar calendar,
            IRecurringOccurrenceRepository occurrences, ITransactionRepository transactions,
            CreditCardInvoiceLifecycle invoiceLifecycle,
            WalletYearProvisioner years) {
        this.years = years;
        this.invoiceLifecycle = invoiceLifecycle;
        this.repository = repository;
        this.mapper = mapper;
        this.query = query;
        this.locks = locks;
        this.synchronizer = synchronizer;
        this.cards = cards;
        this.months = months;
        this.calendar = calendar;
        this.occurrences = occurrences;
        this.transactions = transactions;
    }

    public RecurringTransactionDTO create(RecurringTransactionDTO dto) {
        requireWallet(dto);
        RecurringTransaction entity = mapper.toEntity(dto);
        Wallet wallet = locks.forWallet(dto.getWallet().getUuid());
        entity.setWallet(wallet);
        entity.setCreditCard(dto.getCreditCardUuid() == null ? null : cards.getByUuid(dto.getCreditCardUuid()));
        entity.requireCreditCardForExpense();
        entity.validate();
        wallet.getRecurringTransactions().add(entity);
        repository.save(entity);
        if (entity.getCreditCard() != null) {
            ensureCurrentMonthExists(wallet);
        }
        synchronizer.synchronize(entity);
        invoiceLifecycle.synchronize(entity.getWallet());
        return mapper.toDTO(entity);
    }

    public RecurringTransactionDTO update(UUID uuid, RecurringTransactionDTO dto) {
        locks.forRecurringTransaction(uuid);
        RecurringTransaction entity = query.getByUuid(uuid);
        requireWallet(dto);
        if (!entity.getWallet().getUuid().equals(dto.getWallet().getUuid())) {
            throw new IllegalArgumentException("Recurring transaction wallet cannot be changed");
        }
        boolean requiresCard = entity.getCreditCard() != null
                || entity.getTransactionType() != br.project.mywallet.domain.enums.TransactionType.CREDIT;
        mapper.update(dto, entity);
        entity.setCreditCard(dto.getCreditCardUuid() == null ? null : cards.getByUuid(dto.getCreditCardUuid()));
        if (requiresCard) entity.requireCreditCardForExpense();
        entity.validate();
        if (entity.getCreditCard() != null) {
            ensureCurrentMonthExists(entity.getWallet());
        }
        synchronizer.synchronize(entity);
        if (entity.getCreditCard() != null) {
            for (RecurringOccurrence occ : occurrences.findAllByRecurringTransaction_Uuid(entity.getUuid())) {
                Transaction tx = occ.getTransaction();
                if (occ.canSynchronize() && tx.getCreditCard() == null
                        && !occ.getMonth().period().isBefore(calendar.currentMonth())) {
                    tx.requireMutablePurchase();
                    tx.setBank(entity.getCreditCard().getBank());
                    tx.setPaymentMethod(PaymentMethod.CARD);
                    tx.setCreditCard(entity.getCreditCard());
                    tx.validate();
                    tx.attachToCreditCard();
                    transactions.save(tx);
                }
            }
        }
        invoiceLifecycle.synchronize(entity.getWallet());
        return mapper.toDTO(entity);
    }

    public void delete(UUID uuid) {
        locks.forRecurringTransaction(uuid);
        RecurringTransaction entity = query.getByUuid(uuid);
        entity.deactivate();
        synchronizer.synchronize(entity);
    }

    private void ensureCurrentMonthExists(Wallet wallet) {
        YearMonth current = calendar.currentMonth();
        if (months.findByWallet_UuidAndNameAndYear(wallet.getUuid(), current.getMonth().name(), current.getYear()).isEmpty()) {
            var year = years.ensureYear(wallet, current.getYear());
            synchronizer.populate(year.getMonths());
        }
    }

    private void requireWallet(RecurringTransactionDTO dto) {
        if (dto.getWallet() == null || dto.getWallet().getUuid() == null) {
            throw new IllegalArgumentException("Wallet is required");
        }
    }
}
