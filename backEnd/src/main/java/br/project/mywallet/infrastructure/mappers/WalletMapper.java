package br.project.mywallet.infrastructure.mappers;

import br.project.mywallet.application.dto.WalletDTO;
import br.project.mywallet.domain.model.Wallet;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring", uses = MonthMapper.class)
public interface WalletMapper {
    WalletDTO toDTO(Wallet wallet);

    @Mapping(target = "months", ignore = true)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "uuid", ignore = true)
    @Mapping(target = "owner", ignore = true)
    Wallet toEntity(WalletDTO dto);
}
