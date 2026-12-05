package br.project.mywallet.application.transactions.usecase;

import br.project.mywallet.application.creditcard.usecase.CreditCardInvoiceLifecycle;
import br.project.mywallet.application.creditcard.query.CreditCardQuery;

import br.project.mywallet.application.dto.CloneTransactionsRequest;
import br.project.mywallet.application.dto.TransactionDTO;
import br.project.mywallet.application.month.query.MonthQuery;
import br.project.mywallet.application.transactions.query.TransactionQuery;
import br.project.mywallet.application.wallet.usecase.WalletWriteLock;
import br.project.mywallet.domain.model.DomainValidation;
import br.project.mywallet.infrastructure.mappers.TransactionMapper;
import br.project.mywallet.infrastructure.persistence.ITransactionRepository;
import java.util.HashSet;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CloneTransactionsUseCase {
    private final CreditCardInvoiceLifecycle invoiceLifecycle;
    private final CreditCardQuery cards;
    private final ITransactionRepository repository;
    private final TransactionMapper mapper;
    private final TransactionQuery transactions;
    private final MonthQuery months;
    private final WalletWriteLock locks;

    public CloneTransactionsUseCase(ITransactionRepository repository, TransactionMapper mapper,
            TransactionQuery transactions, MonthQuery months, WalletWriteLock locks,
            CreditCardQuery cards,
            CreditCardInvoiceLifecycle invoiceLifecycle) {
        this.invoiceLifecycle = invoiceLifecycle;
        this.cards = cards;
        this.repository = repository;
        this.mapper = mapper;
        this.transactions = transactions;
        this.months = months;
        this.locks = locks;
    }

    public List<TransactionDTO> cloneTransactions(CloneTransactionsRequest request) {
        DomainValidation.required(request, "Clone request");
        DomainValidation.required(request.targetMonthUuid(), "Target month UUID");
        DomainValidation.required(request.transactionUuids(), "Transaction UUIDs");
        if (request.transactionUuids().isEmpty() || request.transactionUuids().stream().anyMatch(java.util.Objects::isNull)) {
            throw new IllegalArgumentException("Select at least one transaction and provide valid UUIDs");
        }
        if (new HashSet<>(request.transactionUuids()).size() != request.transactionUuids().size()) {
            throw new IllegalArgumentException("Transaction UUIDs must not be repeated");
        }

        locks.forTransactionCloning(request.transactionUuids(), request.targetMonthUuid());
        var targetMonth = months.getByUuid(request.targetMonthUuid());
        var card = request.targetCreditCardUuid() == null ? null : cards.getByUuid(request.targetCreditCardUuid());
        var copies = request.transactionUuids().stream()
                .map(transactions::getByUuid)
                .map(transaction -> transaction.copyTo(targetMonth, card))
                .peek(br.project.mywallet.domain.model.Transaction::requireCreditCardForExpense)
                .toList();
        targetMonth.getTransactions().addAll(copies);
        copies.forEach(tx -> {
            tx.validate();
            tx.attachToCreditCard();
        });
        var saved = repository.saveAll(copies);
        invoiceLifecycle.synchronize(targetMonth.getWallet());
        return saved.stream().map(mapper::toDTO).toList();
    }
}
