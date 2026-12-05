package br.project.mywallet.application.walletyear.usecase;

import br.project.mywallet.application.dto.WalletYearDTO;
import br.project.mywallet.application.recurringtransaction.usecase.RecurringTransactionSynchronizer;
import br.project.mywallet.application.wallet.usecase.WalletWriteLock;
import br.project.mywallet.domain.model.WalletYear;
import br.project.mywallet.infrastructure.mappers.WalletYearMapper;
import br.project.mywallet.infrastructure.persistence.IWalletYearRepository;
import br.project.mywallet.presentation.exception.ConflictException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class WalletYearUseCase {
    private final IWalletYearRepository repository;
    private final WalletYearProvisioner provisioner;
    private final WalletWriteLock locks;
    private final RecurringTransactionSynchronizer synchronizer;
    private final WalletYearMapper mapper;

    public WalletYearUseCase(IWalletYearRepository repository, WalletYearProvisioner provisioner,
            WalletWriteLock locks, RecurringTransactionSynchronizer synchronizer, WalletYearMapper mapper) {
        this.repository = repository;
        this.provisioner = provisioner;
        this.locks = locks;
        this.synchronizer = synchronizer;
        this.mapper = mapper;
    }

    public WalletYearDTO create(WalletYearDTO dto) {
        if (dto.getWallet() == null || dto.getWallet().getUuid() == null) {
            throw new IllegalArgumentException("Wallet is required");
        }
        var wallet = locks.forWallet(dto.getWallet().getUuid());
        WalletYear.validateYear(dto.getYear());
        if (repository.findByWallet_UuidAndYear(wallet.getUuid(), dto.getYear()).isPresent()) {
            throw new ConflictException("A year already exists for this wallet");
        }
        WalletYear year = provisioner.ensureYear(wallet, dto.getYear());
        synchronizer.populate(year.getMonths());
        return mapper.toDTO(year);
    }
}
