package br.project.mywallet.application.transactions.usecase;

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
    private final ITransactionRepository repository;
    private final TransactionMapper mapper;
    private final TransactionQuery query;
    private final MonthQuery parentQuery;

    public TransactionUseCase(ITransactionRepository repository, TransactionMapper mapper, TransactionQuery query, MonthQuery parentQuery) {
        this.repository = repository;
        this.mapper = mapper;
        this.query = query;
        this.parentQuery = parentQuery;
    }

    public TransactionDTO create(TransactionDTO dto) {
        Transaction entity = mapper.toEntity(dto);
        entity.setId(null);
        if (dto.getMonth() == null || dto.getMonth().getUuid() == null) {
            throw new IllegalArgumentException("Month is required");
        }
        entity.setMonth(parentQuery.getByUuid(dto.getMonth().getUuid()));
        entity.validate();
        return mapper.toDTO(repository.save(entity));
    }

    public TransactionDTO update(UUID uuid, TransactionDTO dto) {
        Transaction entity = query.getByUuid(uuid);
        if (dto.getMonth() == null || dto.getMonth().getUuid() == null) {
            throw new IllegalArgumentException("Month is required");
        }
        entity.setMonth(parentQuery.getByUuid(dto.getMonth().getUuid()));
        entity.setDate(dto.getDate());
        entity.setDescription(dto.getDescription());
        entity.setAmount(dto.getAmount());
        entity.setInstallments(dto.getInstallments());
        entity.setIncome(dto.getIncome());
        entity.setBank(dto.getBank());
        entity.setPaymentMethod(dto.getPaymentMethod());
        entity.setStatus(dto.getStatus());
        entity.setResponsiblePerson(dto.getResponsiblePerson());
        entity.setTransactionType(dto.getTransactionType());
        entity.validate();
        return mapper.toDTO(repository.save(entity));
    }

    public void delete(UUID uuid) {
        repository.delete(query.getByUuid(uuid));
    }
}
