package br.project.mywallet.application.wallet.query;

import java.util.UUID;
import br.project.mywallet.application.auth.CurrentUser;
import br.project.mywallet.application.dto.WalletDTO;
import br.project.mywallet.presentation.exception.ResourceNotFoundException;
import br.project.mywallet.domain.model.Wallet;
import br.project.mywallet.infrastructure.mappers.WalletMapper;
import br.project.mywallet.infrastructure.persistence.IWalletRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class WalletQuery {
    private final IWalletRepository repository;
    private final WalletMapper mapper;
    private final CurrentUser currentUser;

    public WalletQuery(IWalletRepository repository, WalletMapper mapper, CurrentUser currentUser) {
        this.repository = repository;
        this.mapper = mapper;
        this.currentUser = currentUser;
    }

    public Wallet getByUuid(UUID uuid) {
        return repository.findByUuidAndOwner_Uuid(uuid, currentUser.uuid())
                .orElseThrow(() -> new ResourceNotFoundException("Wallet not found: " + uuid));
    }

    public WalletDTO findByUuid(UUID uuid) {
        return mapper.toDTO(getByUuid(uuid));
    }

    public List<WalletDTO> findAll() {
        return repository.findAllByOwner_Uuid(currentUser.uuid()).stream().map(mapper::toDTO).toList();
    }
}
