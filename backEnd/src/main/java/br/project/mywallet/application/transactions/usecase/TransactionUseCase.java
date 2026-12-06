package br.project.mywallet.application.transactions.usecase;

import br.project.mywallet.application.creditcard.usecase.CreditCardInvoiceLifecycle;

import br.project.mywallet.application.wallet.usecase.WalletWriteLock;
import br.project.mywallet.infrastructure.persistence.IRecurringOccurrenceRepository;
import br.project.mywallet.application.creditcard.query.CreditCardQuery;

import java.util.UUID;
import br.project.mywallet.application.dto.TransactionDTO;
import br.project.mywallet.application.transactions.query.TransactionQuery;
import br.project.mywallet.application.month.query.MonthQuery;
import br.project.mywallet.domain.model.Transaction;
import br.project.mywallet.infrastructure.mappers.TransactionMapper;
import br.project.mywallet.infrastructure.persistence.ITransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class TransactionUseCase {
    private final CreditCardInvoiceLifecycle invoiceLifecycle;
    private final ITransactionRepository repository;
    private final TransactionMapper mapper;
    private final TransactionQuery query;
    private final MonthQuery parentQuery;
    private final WalletWriteLock locks;
    private final IRecurringOccurrenceRepository occurrences;
    private final CreditCardQuery cards;
    private final TransactionInstallmentCreator installments;

    public TransactionUseCase(ITransactionRepository repository, TransactionMapper mapper, TransactionQuery query, MonthQuery parentQuery,
            WalletWriteLock locks,
            IRecurringOccurrenceRepository occurrences, CreditCardQuery cards,
            CreditCardInvoiceLifecycle invoiceLifecycle, TransactionInstallmentCreator installments) {
        this.installments = installments;
        this.invoiceLifecycle = invoiceLifecycle;
        this.repository = repository;
        this.mapper = mapper;
        this.query = query;
        this.parentQuery = parentQuery;
        this.locks = locks;
        this.occurrences = occurrences;
        this.cards = cards;
    }

    public TransactionDTO create(TransactionDTO dto) {
        Transaction entity = mapper.toEntity(dto);
        entity.setId(null);
        if (dto.getMonth() == null || dto.getMonth().getUuid() == null) {
            throw new IllegalArgumentException("Month is required");
        }
        locks.forMonth(dto.getMonth().getUuid());
        entity.setMonth(parentQuery.getByUuid(dto.getMonth().getUuid()));
        entity.setCreditCard(dto.getCreditCardUuid() == null ? null : cards.getByUuid(dto.getCreditCardUuid()));
        entity.requireCreditCardForExpense();
        entity.validate();
        if (entity.getInstallments() > 1) {
            entity = installments.create(entity);
        } else {
            entity.attachToCreditCard();
            entity.getMonth().getTransactions().add(entity);
            repository.save(entity);
        }
        invoiceLifecycle.synchronize(entity.getMonth().getWallet());
        return mapper.toDTO(entity);
    }

    public TransactionDTO update(UUID uuid, TransactionDTO dto) {
        locks.forTransactionChange(uuid, dto.getMonth() == null ? null : dto.getMonth().getUuid());
        Transaction entity = query.getByUuid(uuid);
        if (dto.getMonth() == null || dto.getMonth().getUuid() == null) {
            throw new IllegalArgumentException("Month is required");
        }
        Transaction revision = mapper.toEntity(dto);
        revision.setMonth(parentQuery.getByUuid(dto.getMonth().getUuid()));
        revision.setCreditCard(dto.getCreditCardUuid() == null ? null : cards.getByUuid(dto.getCreditCardUuid()));
        if (entity.getCreditCard() != null || entity.getTransactionType() != br.project.mywallet.domain.enums.TransactionType.CREDIT) {
            revision.requireCreditCardForExpense();
        }
        var oldWallet = entity.getMonth().getWallet();
        entity.revise(revision);
        repository.save(entity);
        invoiceLifecycle.synchronize(oldWallet);
        if (!oldWallet.getUuid().equals(entity.getMonth().getWallet().getUuid())) {
            invoiceLifecycle.synchronize(entity.getMonth().getWallet());
        }
        return mapper.toDTO(entity);
    }

    public void delete(UUID uuid) {
        locks.forTransactionChange(uuid, null);
        Transaction entity = query.getByUuid(uuid);
        entity.requireMutablePurchase();
        if (entity.getRecurringOccurrence() != null) {
            var occurrence = entity.getRecurringOccurrence();
            occurrence.skip();
            occurrences.saveAndFlush(occurrence);
        }
        entity.getMonth().getTransactions().remove(entity);
        entity.detachFromCreditCard();
        entity.setCreditCardInvoice(null);
        repository.delete(entity);
        repository.flush();
        invoiceLifecycle.synchronize(entity.getMonth().getWallet());
    }
}
