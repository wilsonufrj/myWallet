package br.project.mywallet.application.transactions.query;

import java.util.UUID;
import br.project.mywallet.application.auth.CurrentUser;
import br.project.mywallet.application.dto.TransactionDTO;
import br.project.mywallet.presentation.exception.ResourceNotFoundException;
import br.project.mywallet.domain.model.Transaction;
import br.project.mywallet.infrastructure.mappers.TransactionMapper;
import br.project.mywallet.infrastructure.persistence.ITransactionRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class TransactionQuery {
    private final ITransactionRepository repository;
    private final TransactionMapper mapper;
    private final CurrentUser currentUser;

    public TransactionQuery(ITransactionRepository repository, TransactionMapper mapper, CurrentUser currentUser) {
        this.repository = repository;
        this.mapper = mapper;
        this.currentUser = currentUser;
    }

    public Transaction getByUuid(UUID uuid) {
        return repository.findByUuidAndMonth_Wallet_Owner_Uuid(uuid, currentUser.uuid())
                .orElseThrow(() -> new ResourceNotFoundException("Transaction not found: " + uuid));
    }

    public TransactionDTO findByUuid(UUID uuid) {
        return mapper.toDTO(getByUuid(uuid));
    }

    public List<TransactionDTO> findAll() {
        return repository.findAllByMonth_Wallet_Owner_Uuid(currentUser.uuid()).stream().map(mapper::toDTO).toList();
    }
}
