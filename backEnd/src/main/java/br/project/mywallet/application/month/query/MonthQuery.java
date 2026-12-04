package br.project.mywallet.application.month.query;

import java.util.UUID;
import br.project.mywallet.application.auth.CurrentUser;
import br.project.mywallet.application.dto.MonthDTO;
import br.project.mywallet.presentation.exception.ResourceNotFoundException;
import br.project.mywallet.domain.model.Month;
import br.project.mywallet.infrastructure.mappers.MonthMapper;
import br.project.mywallet.infrastructure.persistence.IMonthRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class MonthQuery {
    private final IMonthRepository repository;
    private final MonthMapper mapper;
    private final CurrentUser currentUser;

    public MonthQuery(IMonthRepository repository, MonthMapper mapper, CurrentUser currentUser) {
        this.repository = repository;
        this.mapper = mapper;
        this.currentUser = currentUser;
    }

    public Month getByUuid(UUID uuid) {
        return repository.findByUuidAndWallet_Owner_Uuid(uuid, currentUser.uuid())
                .orElseThrow(() -> new ResourceNotFoundException("Month not found: " + uuid));
    }

    public MonthDTO findByUuid(UUID uuid) {
        return mapper.toDTO(getByUuid(uuid));
    }

    public List<MonthDTO> findAll() {
        return repository.findAllByWallet_Owner_Uuid(currentUser.uuid()).stream().map(mapper::toDTO).toList();
    }
}
