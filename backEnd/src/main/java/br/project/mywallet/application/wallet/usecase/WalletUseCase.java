package br.project.mywallet.application.wallet.usecase;

import br.project.mywallet.infrastructure.persistence.ICreditCardInvoiceRepository;

import br.project.mywallet.application.month.query.FinancialCalendar;

import java.util.UUID;
import br.project.mywallet.application.auth.CurrentUser;
import br.project.mywallet.application.user.query.UserQuery;
import br.project.mywallet.application.dto.WalletDTO;
import br.project.mywallet.application.wallet.query.WalletQuery;
import br.project.mywallet.domain.model.Wallet;
import br.project.mywallet.infrastructure.mappers.WalletMapper;
import br.project.mywallet.infrastructure.persistence.IWalletRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class WalletUseCase {
    private final ICreditCardInvoiceRepository invoices;
    private final IWalletRepository repository;
    private final WalletMapper mapper;
    private final WalletQuery query;
    private final CurrentUser currentUser;
    private final UserQuery users;
    private final FinancialCalendar calendar;
    private final WalletWriteLock locks;

    public WalletUseCase(IWalletRepository repository, WalletMapper mapper, WalletQuery query, CurrentUser currentUser, UserQuery users,
            FinancialCalendar calendar, WalletWriteLock locks,
            ICreditCardInvoiceRepository invoices) {
        this.invoices = invoices;
        this.repository = repository;
        this.mapper = mapper;
        this.query = query;
        this.currentUser = currentUser;
        this.users = users;
        this.calendar = calendar;
        this.locks = locks;
    }

    public WalletDTO create(WalletDTO dto) {
        Wallet entity = mapper.toEntity(dto);
        entity.setId(null);
        entity.setOwner(users.getByUuid(currentUser.uuid()));
        entity.validate();
        entity.initializeProjection(calendar.currentMonth().getYear());
        return mapper.toDTO(repository.save(entity));
    }

    public WalletDTO update(UUID uuid, WalletDTO dto) {
        locks.forWallet(uuid);
        Wallet entity = query.getByUuid(uuid);
        entity.setName(dto.getName());
        entity.validate();
        return mapper.toDTO(repository.save(entity));
    }

    public void delete(UUID uuid) {
        locks.forWallet(uuid);
        Wallet wallet = query.getByUuid(uuid);
        var cycles = invoices.findAllByCreditCard_Wallet_Uuid(uuid);
        for (var cycle : cycles) {
            for (var tx : java.util.List.copyOf(cycle.getTransactions())) tx.setCreditCardInvoice(null);
        }
        invoices.deleteAll(cycles);
        invoices.flush();
        // Remove occurrences through months before deleting rules whose database
        // foreign keys also cascade to those same occurrences.
        wallet.getYears().clear();
        repository.flush();
        wallet.getMonths().clear();
        repository.delete(wallet);
    }
}
