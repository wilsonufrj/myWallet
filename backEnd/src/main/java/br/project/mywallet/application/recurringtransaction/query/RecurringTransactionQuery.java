package br.project.mywallet.application.recurringtransaction.query;

import br.project.mywallet.application.auth.CurrentUser;
import br.project.mywallet.application.dto.RecurringTransactionDTO;
import br.project.mywallet.application.wallet.query.WalletQuery;
import br.project.mywallet.domain.model.RecurringTransaction;
import br.project.mywallet.infrastructure.mappers.RecurringTransactionMapper;
import br.project.mywallet.infrastructure.persistence.IRecurringTransactionRepository;
import br.project.mywallet.presentation.exception.ResourceNotFoundException;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class RecurringTransactionQuery {
    private final IRecurringTransactionRepository repository;
    private final RecurringTransactionMapper mapper;
    private final CurrentUser currentUser;
    private final WalletQuery wallets;

    public RecurringTransactionQuery(IRecurringTransactionRepository repository, RecurringTransactionMapper mapper,
            CurrentUser currentUser, WalletQuery wallets) {
        this.repository = repository;
        this.mapper = mapper;
        this.currentUser = currentUser;
        this.wallets = wallets;
    }

    public RecurringTransaction getByUuid(UUID uuid) {
        return repository.findByUuidAndActiveTrueAndWallet_Owner_Uuid(uuid, currentUser.uuid())
                .orElseThrow(() -> new ResourceNotFoundException("Recurring transaction not found: " + uuid));
    }

    public RecurringTransactionDTO findByUuid(UUID uuid) {
        return mapper.toDTO(getByUuid(uuid));
    }

    public List<RecurringTransactionDTO> findAll(UUID walletUuid) {
        if (walletUuid == null) {
            throw new IllegalArgumentException("Wallet UUID is required");
        }
        wallets.getByUuid(walletUuid);
        return repository.findAllByActiveTrueAndWallet_UuidAndWallet_Owner_Uuid(walletUuid, currentUser.uuid())
                .stream().map(mapper::toDTO).toList();
    }
}
