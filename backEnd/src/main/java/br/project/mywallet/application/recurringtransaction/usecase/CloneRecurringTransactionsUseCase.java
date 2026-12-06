package br.project.mywallet.application.recurringtransaction.usecase;

import br.project.mywallet.application.creditcard.query.CreditCardQuery;
import br.project.mywallet.application.month.query.FinancialCalendar;

import br.project.mywallet.application.dto.CloneRecurringTransactionsRequest;
import br.project.mywallet.application.dto.RecurringTransactionDTO;
import br.project.mywallet.application.recurringtransaction.query.RecurringTransactionQuery;
import br.project.mywallet.application.wallet.query.WalletQuery;
import br.project.mywallet.application.wallet.usecase.WalletWriteLock;
import br.project.mywallet.domain.model.DomainValidation;
import br.project.mywallet.infrastructure.mappers.RecurringTransactionMapper;
import br.project.mywallet.infrastructure.persistence.IRecurringTransactionRepository;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CloneRecurringTransactionsUseCase {
    private final CreditCardQuery cards;
    private final IRecurringTransactionRepository repository;
    private final RecurringTransactionMapper mapper;
    private final RecurringTransactionQuery recurring;
    private final WalletQuery wallets;
    private final WalletWriteLock locks;
    private final RecurringTransactionSynchronizer synchronizer;
    private final FinancialCalendar calendar;

    public CloneRecurringTransactionsUseCase(IRecurringTransactionRepository repository, RecurringTransactionMapper mapper,
            RecurringTransactionQuery recurring, WalletQuery wallets, WalletWriteLock locks,
            RecurringTransactionSynchronizer synchronizer,
            CreditCardQuery cards, FinancialCalendar calendar) {
        this.calendar = calendar;
        this.cards = cards;
        this.repository = repository;
        this.mapper = mapper;
        this.recurring = recurring;
        this.wallets = wallets;
        this.locks = locks;
        this.synchronizer = synchronizer;
    }

    public List<RecurringTransactionDTO> cloneRecurringTransactions(CloneRecurringTransactionsRequest request) {
        DomainValidation.required(request, "Clone request");
        DomainValidation.required(request.targetWalletUuid(), "Target wallet UUID");
        DomainValidation.required(request.recurringTransactionUuids(), "Recurring transaction UUIDs");
        if (request.recurringTransactionUuids().isEmpty()
                || request.recurringTransactionUuids().stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("Select at least one recurring transaction and provide valid UUIDs");
        }
        if (new HashSet<>(request.recurringTransactionUuids()).size() != request.recurringTransactionUuids().size()) {
            throw new IllegalArgumentException("Recurring transaction UUIDs must not be repeated");
        }

        locks.forRecurringTransactionCloning(request.recurringTransactionUuids(), request.targetWalletUuid());
        var target = wallets.getByUuid(request.targetWalletUuid());
        var card = request.targetCreditCardUuid() == null ? null : cards.getByUuid(request.targetCreditCardUuid());
        var copies = request.recurringTransactionUuids().stream()
                .map(recurring::getByUuid)
                .map(rule -> rule.copyTo(target, card, calendar.currentMonth()))
                .peek(br.project.mywallet.domain.model.RecurringTransaction::requireCreditCardForExpense)
                .toList();
        target.getRecurringTransactions().addAll(copies);
        var saved = repository.saveAll(copies);
        saved.forEach(synchronizer::synchronize);
        return saved.stream().map(mapper::toDTO).toList();
    }
}
