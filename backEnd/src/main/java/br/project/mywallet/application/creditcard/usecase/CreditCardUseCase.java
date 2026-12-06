package br.project.mywallet.application.creditcard.usecase;

import br.project.mywallet.application.walletyear.usecase.WalletYearProvisioner;

import br.project.mywallet.application.auth.CurrentUser;
import br.project.mywallet.application.creditcard.query.CreditCardQuery;
import br.project.mywallet.application.dto.AssignCreditCardExpensesRequest;
import br.project.mywallet.application.dto.CreditCardDTO;
import br.project.mywallet.application.dto.CreditCardExpenseRequest;
import br.project.mywallet.application.dto.TransactionDTO;
import br.project.mywallet.application.month.query.FinancialCalendar;
import br.project.mywallet.application.recurringtransaction.usecase.RecurringTransactionSynchronizer;
import br.project.mywallet.application.wallet.usecase.WalletWriteLock;
import br.project.mywallet.domain.enums.PaymentMethod;
import br.project.mywallet.domain.enums.RecurringCategory;
import br.project.mywallet.domain.enums.Status;
import br.project.mywallet.domain.enums.TransactionType;
import br.project.mywallet.domain.model.CreditCard;
import br.project.mywallet.domain.model.DomainValidation;
import br.project.mywallet.domain.model.Month;
import br.project.mywallet.domain.model.RecurringOccurrence;
import br.project.mywallet.domain.model.RecurringTransaction;
import br.project.mywallet.domain.model.Transaction;
import br.project.mywallet.domain.model.Wallet;
import br.project.mywallet.infrastructure.mappers.CreditCardMapper;
import br.project.mywallet.infrastructure.mappers.TransactionMapper;
import br.project.mywallet.infrastructure.persistence.ICreditCardRepository;
import br.project.mywallet.infrastructure.persistence.IMonthRepository;
import br.project.mywallet.infrastructure.persistence.IRecurringOccurrenceRepository;
import br.project.mywallet.infrastructure.persistence.IRecurringTransactionRepository;
import br.project.mywallet.infrastructure.persistence.ITransactionRepository;
import br.project.mywallet.presentation.exception.ConflictException;
import br.project.mywallet.presentation.exception.ResourceNotFoundException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CreditCardUseCase {
    private final CreditCardInvoiceLifecycle invoiceLifecycle;
    private final ICreditCardRepository repository;
    private final CreditCardMapper mapper;
    private final WalletWriteLock locks;
    private final CreditCardQuery query;
    private final ITransactionRepository transactions;
    private final IRecurringTransactionRepository recurring;
    private final IRecurringOccurrenceRepository occurrences;
    private final IMonthRepository months;
    private final RecurringTransactionSynchronizer synchronizer;
    private final TransactionMapper transactionMapper;
    private final CurrentUser currentUser;
    private final FinancialCalendar calendar;
    private final WalletYearProvisioner years;

    public CreditCardUseCase(ICreditCardRepository repository, CreditCardMapper mapper, WalletWriteLock locks,
            CreditCardQuery query, ITransactionRepository transactions, IRecurringTransactionRepository recurring,
            IRecurringOccurrenceRepository occurrences, IMonthRepository months,
            RecurringTransactionSynchronizer synchronizer, TransactionMapper transactionMapper,
            CurrentUser currentUser, FinancialCalendar calendar,
            CreditCardInvoiceLifecycle invoiceLifecycle,
            WalletYearProvisioner years) {
        this.years = years;
        this.invoiceLifecycle = invoiceLifecycle;
        this.repository = repository;
        this.mapper = mapper;
        this.locks = locks;
        this.query = query;
        this.transactions = transactions;
        this.recurring = recurring;
        this.occurrences = occurrences;
        this.months = months;
        this.synchronizer = synchronizer;
        this.transactionMapper = transactionMapper;
        this.currentUser = currentUser;
        this.calendar = calendar;
    }

    public CreditCardDTO create(CreditCardDTO dto) {
        if (dto.getWallet() == null || dto.getWallet().getUuid() == null) {
            throw new IllegalArgumentException("Wallet is required");
        }
        var card = mapper.toEntity(dto);
        card.setWallet(locks.forWallet(dto.getWallet().getUuid()));
        card.validate();
        return mapper.toDTO(repository.save(card));
    }

    public CreditCardDTO update(UUID uuid, CreditCardDTO dto) {
        locks.forCreditCard(uuid);
        var card = query.getByUuid(uuid);
        boolean hasLinked = hasLinkedRecords(uuid);
        try {
            card.revise(dto.getName(), dto.getBank(), dto.getPaymentDay(), dto.getCreditLimit(), hasLinked);
        } catch (IllegalStateException ex) {
            throw new ConflictException(ex.getMessage());
        }
        return mapper.toDTO(repository.save(card));
    }

    public void delete(UUID uuid) {
        locks.forCreditCard(uuid);
        var card = query.getByUuid(uuid);
        if (hasLinkedRecords(uuid)) {
            throw new ConflictException("Credit card cannot be deleted while it has linked expenses or recurring transactions");
        }
        if (card.getWallet() != null && card.getWallet().getCreditCards() != null) {
            card.getWallet().getCreditCards().remove(card);
        }
        repository.delete(card);
    }

    public CreditCardDTO updateLimit(UUID uuid, BigDecimal creditLimit) {
        locks.forCreditCard(uuid);
        var card = query.getByUuid(uuid);
        card.changeCreditLimit(creditLimit);
        return mapper.toDTO(repository.save(card));
    }

    public List<TransactionDTO> createExpense(UUID creditCardUuid, CreditCardExpenseRequest request) {
        locks.forCreditCard(creditCardUuid);
        CreditCard card = query.getByUuid(creditCardUuid);
        DomainValidation.required(request, "Expense");
        DomainValidation.required(request.date(), "Date");
        DomainValidation.text(request.description(), "Description", 255);
        DomainValidation.text(request.responsiblePerson(), "Responsible person", 255);

        int totalInstallments = request.installments() == null ? 1 : request.installments();
        Status status = Status.PAID;
        BigDecimal totalAmount = DomainValidation.money(request.amount(), "Amount");
        List<BigDecimal> amounts = CreditCard.splitAmount(totalAmount, totalInstallments);
        List<LocalDate> dates = card.installmentDates(request.date(), totalInstallments);

        // Pre-resolve/create required months first so any recurring sync runs before limit verification.
        Map<YearMonth, Month> resolvedMonths = new LinkedHashMap<>();
        for (LocalDate date : dates) {
            YearMonth period = YearMonth.from(date);
            resolvedMonths.computeIfAbsent(period, p -> findOrCreateMonth(card.getWallet(), p));
        }

        card.requireAvailableLimit(totalAmount, status, null);

        UUID groupUuid = totalInstallments > 1 ? UUID.randomUUID() : null;
        String description = request.description().trim();
        String responsiblePerson = request.responsiblePerson().trim();

        List<Transaction> created = new ArrayList<>(totalInstallments);
        for (int i = 0; i < totalInstallments; i++) {
            LocalDate installmentDate = dates.get(i);
            Month month = resolvedMonths.get(YearMonth.from(installmentDate));
            Transaction tx = new Transaction();
            tx.setDate(installmentDate);
            tx.setDescription(description);
            tx.setAmount(amounts.get(i));
            tx.setInstallments(totalInstallments);
            tx.setInstallmentNumber(i + 1);
            tx.setInstallmentGroupUuid(groupUuid);
            tx.completeInstallmentSchedule();
            tx.setIncome(false);
            tx.setBank(card.getBank());
            tx.setPaymentMethod(PaymentMethod.CARD);
            tx.setTransactionType(TransactionType.CREDIT);
            tx.setStatus(status);
            tx.setResponsiblePerson(responsiblePerson);
            tx.setMonth(month);
            tx.setCreditCard(card);
            tx.validate();
            tx.attachToCreditCard();
            month.getTransactions().add(tx);
            created.add(transactions.save(tx));
        }
        invoiceLifecycle.synchronize(card.getWallet());
        return created.stream().map(transactionMapper::toDTO).toList();
    }

    public void deleteInstallmentGroup(UUID creditCardUuid, UUID groupUuid) {
        locks.forCreditCard(creditCardUuid);
        query.getByUuid(creditCardUuid);
        List<Transaction> items = transactions
                .findAllByCreditCard_UuidAndInstallmentGroupUuidAndMonth_Wallet_Owner_UuidOrderByInstallmentNumberAsc(
                        creditCardUuid, groupUuid, currentUser.uuid());
        if (items.isEmpty()) {
            throw new ResourceNotFoundException("Installment group not found: " + groupUuid);
        }
        items.forEach(Transaction::requireMutablePurchase);
        for (Transaction tx : items) {
            tx.getMonth().getTransactions().remove(tx);
            tx.detachFromCreditCard();
            tx.setCreditCardInvoice(null);
            transactions.delete(tx);
        }
        transactions.flush();
        invoiceLifecycle.synchronize(items.get(0).getMonth().getWallet());
    }

    public CreditCardDTO assignExpenses(UUID creditCardUuid, AssignCreditCardExpensesRequest request) {
        locks.forCreditCard(creditCardUuid);
        CreditCard card = query.getByUuid(creditCardUuid);
        DomainValidation.required(request, "Assignment request");

        List<UUID> recurringUuids = request.recurringTransactionUuids() == null
                ? List.of() : request.recurringTransactionUuids();
        List<UUID> transactionUuids = request.transactionUuids() == null
                ? List.of() : request.transactionUuids();

        if (recurringUuids.isEmpty() && transactionUuids.isEmpty()) {
            throw new IllegalArgumentException("Select at least one expense or recurring transaction to assign");
        }

        UUID ownerUuid = currentUser.uuid();
        UUID walletUuid = card.getWallet().getUuid();

        for (UUID recUuid : recurringUuids) {
            RecurringTransaction rule = recurring.findByUuidAndActiveTrueAndWallet_Owner_Uuid(recUuid, ownerUuid)
                    .orElseThrow(() -> new ResourceNotFoundException("Recurring transaction not found: " + recUuid));
            if (!walletUuid.equals(rule.getWallet().getUuid())) {
                throw new IllegalArgumentException("Credit card and recurring transaction must belong to the same wallet");
            }
            if (rule.getTransactionType() != TransactionType.CREDIT
                    || rule.getCategory() != RecurringCategory.NON_NEGOTIABLE_LUXURY) {
                throw new IllegalArgumentException("Only credit recurring expenses can be assigned to a credit card");
            }
            rule.setBank(card.getBank());
            rule.setPaymentMethod(PaymentMethod.CARD);
            rule.setCreditCard(card);
            rule.validate();
            recurring.save(rule);
            findOrCreateMonth(card.getWallet(), calendar.currentMonth());
            synchronizer.synchronize(rule);

            for (RecurringOccurrence occ : occurrences.findAllByRecurringTransaction_Uuid(rule.getUuid())) {
                Transaction tx = occ.getTransaction();
                if (tx != null && tx.getCreditCard() == null
                        && !occ.getMonth().period().isBefore(calendar.currentMonth())) {
                    attachExistingTransactionToCard(tx, card);
                }
            }
        }

        for (UUID txUuid : transactionUuids) {
            Transaction tx = transactions.findByUuidAndMonth_Wallet_Owner_Uuid(txUuid, ownerUuid)
                    .orElseThrow(() -> new ResourceNotFoundException("Transaction not found: " + txUuid));
            if (!walletUuid.equals(tx.getMonth().getWallet().getUuid())) {
                throw new IllegalArgumentException("Credit card and transaction must belong to the same wallet");
            }
            if (Boolean.TRUE.equals(tx.getIncome()) || tx.getTransactionType() != TransactionType.CREDIT) {
                throw new IllegalArgumentException("Only credit expenses can be assigned to a credit card");
            }
            if (tx.getCreditCard() != null && card.getUuid().equals(tx.getCreditCard().getUuid())) {
                continue;
            }
            attachExistingTransactionToCard(tx, card);
        }

        invoiceLifecycle.synchronize(card.getWallet());
        return mapper.toDTO(card);
    }

    private void attachExistingTransactionToCard(Transaction tx, CreditCard card) {
        tx.requireMutablePurchase();
        tx.detachFromCreditCard();
        tx.setCreditCardInvoice(null);
        tx.setBank(card.getBank());
        tx.setPaymentMethod(PaymentMethod.CARD);
        tx.setCreditCard(card);
        tx.validate();
        tx.attachToCreditCard();
        transactions.save(tx);
    }

    private boolean hasLinkedRecords(UUID creditCardUuid) {
        return transactions.existsByCreditCard_Uuid(creditCardUuid)
                || recurring.existsByCreditCard_Uuid(creditCardUuid);
    }

    private Month findOrCreateMonth(Wallet wallet, YearMonth period) {
        String monthName = period.getMonth().name();
        return months.findByWallet_UuidAndNameAndYear(wallet.getUuid(), monthName, period.getYear())
                .orElseGet(() -> {
                    var year = years.ensureYear(wallet, period.getYear());
                    synchronizer.populate(year.getMonths());
                    Month month = year.getMonths().stream().filter(m -> m.period().equals(period)).findFirst().orElseThrow();
                    return month;
                });
    }
}
