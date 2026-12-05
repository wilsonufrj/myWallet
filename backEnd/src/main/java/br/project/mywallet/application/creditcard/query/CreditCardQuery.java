package br.project.mywallet.application.creditcard.query;

import br.project.mywallet.infrastructure.persistence.ICreditCardInvoiceRepository;

import br.project.mywallet.application.auth.CurrentUser;
import br.project.mywallet.application.dto.CreditCardDTO;
import br.project.mywallet.application.dto.CreditCardInvoiceDTO;
import br.project.mywallet.application.dto.UnassignedCreditExpensesDTO;
import br.project.mywallet.application.month.query.MonthQuery;
import br.project.mywallet.application.wallet.query.WalletQuery;
import br.project.mywallet.domain.enums.TransactionType;
import br.project.mywallet.domain.model.CreditCard;
import br.project.mywallet.infrastructure.mappers.CreditCardMapper;
import br.project.mywallet.infrastructure.mappers.RecurringTransactionMapper;
import br.project.mywallet.infrastructure.mappers.TransactionMapper;
import br.project.mywallet.infrastructure.persistence.ICreditCardRepository;
import br.project.mywallet.infrastructure.persistence.IRecurringTransactionRepository;
import br.project.mywallet.infrastructure.persistence.ITransactionRepository;
import br.project.mywallet.presentation.exception.ResourceNotFoundException;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class CreditCardQuery {
    private final ICreditCardInvoiceRepository invoices;
    private final ICreditCardRepository repository;
    private final ITransactionRepository transactions;
    private final IRecurringTransactionRepository recurring;
    private final CreditCardMapper mapper;
    private final TransactionMapper transactionMapper;
    private final RecurringTransactionMapper recurringMapper;
    private final CurrentUser currentUser;
    private final WalletQuery wallets;
    private final MonthQuery months;

    public CreditCardQuery(ICreditCardRepository repository, ITransactionRepository transactions,
            IRecurringTransactionRepository recurring, CreditCardMapper mapper,
            TransactionMapper transactionMapper, RecurringTransactionMapper recurringMapper,
            CurrentUser currentUser, WalletQuery wallets, MonthQuery months,
            ICreditCardInvoiceRepository invoices) {
        this.invoices = invoices;
        this.repository = repository;
        this.transactions = transactions;
        this.recurring = recurring;
        this.mapper = mapper;
        this.transactionMapper = transactionMapper;
        this.recurringMapper = recurringMapper;
        this.currentUser = currentUser;
        this.wallets = wallets;
        this.months = months;
    }

    public CreditCard getByUuid(UUID uuid) {
        return repository.findByUuidAndWallet_Owner_Uuid(uuid, currentUser.uuid())
                .orElseThrow(() -> new ResourceNotFoundException("Credit card not found: " + uuid));
    }

    public CreditCardDTO findByUuid(UUID uuid) {
        return mapper.toDTO(getByUuid(uuid));
    }

    public List<CreditCardDTO> findAll(UUID walletUuid) {
        wallets.getByUuid(walletUuid);
        return cards(walletUuid).stream().map(mapper::toDTO).toList();
    }

    public UnassignedCreditExpensesDTO findUnassignedExpenses(UUID walletUuid) {
        wallets.getByUuid(walletUuid);
        var unassignedTransactions = transactions
                .findAllByMonth_Wallet_UuidAndMonth_Wallet_Owner_UuidAndIncomeFalseAndTransactionTypeAndCreditCardIsNullOrderByDateDescUuidAsc(
                        walletUuid, currentUser.uuid(), TransactionType.CREDIT)
                .stream().map(transactionMapper::toDTO).toList();
        var unassignedRecurring = recurring
                .findAllByActiveTrueAndWallet_UuidAndWallet_Owner_UuidAndTransactionTypeAndCreditCardIsNullOrderByDescriptionAscUuidAsc(
                        walletUuid, currentUser.uuid(), TransactionType.CREDIT)
                .stream().map(recurringMapper::toDTO).toList();
        return new UnassignedCreditExpensesDTO(unassignedTransactions, unassignedRecurring);
    }

    public CreditCardInvoiceDTO findInvoice(UUID uuid, YearMonth paymentMonth) {
        return invoice(getByUuid(uuid), paymentMonth);
    }

    private CreditCardInvoiceDTO invoice(CreditCard card, YearMonth paymentMonth) {
        return mapper.toDTO(invoices.findByCreditCard_UuidAndCreditCard_Wallet_Owner_UuidAndPaymentDateBetween(
                card.getUuid(), currentUser.uuid(), paymentMonth.atDay(1), paymentMonth.atEndOfMonth())
                .orElseGet(() -> card.invoice(paymentMonth, List.of())));
    }

    public List<CreditCardInvoiceDTO> findInvoicesForMonth(UUID monthUuid) {
        var month = months.getByUuid(monthUuid);
        if (month.period().equals(YearMonth.of(1, 1))) {
            return List.of();
        }
        return cards(month.getWallet().getUuid()).stream()
                .map(card -> invoice(card, month.period()))
                .filter(invoice -> !invoice.transactions().isEmpty())
                .toList();
    }

    private List<CreditCard> cards(UUID walletUuid) {
        return repository.findAllByWallet_UuidAndWallet_Owner_UuidOrderByNameAscUuidAsc(walletUuid, currentUser.uuid());
    }
}
