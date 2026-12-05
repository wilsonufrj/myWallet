package br.project.mywallet.application.walletyear.query;

import br.project.mywallet.application.auth.CurrentUser;
import br.project.mywallet.application.dto.WalletYearDTO;
import br.project.mywallet.application.wallet.query.WalletQuery;
import br.project.mywallet.domain.model.WalletYear;
import br.project.mywallet.infrastructure.mappers.WalletYearMapper;
import br.project.mywallet.infrastructure.persistence.IWalletYearRepository;
import br.project.mywallet.presentation.exception.ResourceNotFoundException;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class WalletYearQuery {
    private final IWalletYearRepository repository;
    private final WalletYearMapper mapper;
    private final CurrentUser currentUser;
    private final WalletQuery wallets;

    public WalletYearQuery(IWalletYearRepository repository, WalletYearMapper mapper,
            CurrentUser currentUser, WalletQuery wallets) {
        this.repository = repository;
        this.mapper = mapper;
        this.currentUser = currentUser;
        this.wallets = wallets;
    }

    public WalletYear getByUuid(UUID uuid) {
        return repository.findByUuidAndWallet_Owner_Uuid(uuid, currentUser.uuid())
                .orElseThrow(() -> new ResourceNotFoundException("Year not found: " + uuid));
    }

    public WalletYearDTO findByUuid(UUID uuid) { return mapper.toDTO(getByUuid(uuid)); }

    public List<WalletYearDTO> findAll(UUID walletUuid) {
        wallets.getByUuid(walletUuid);
        return repository.findAllByWallet_UuidAndWallet_Owner_UuidOrderByYearAsc(walletUuid, currentUser.uuid())
                .stream().map(mapper::toDTO).toList();
    }
}
