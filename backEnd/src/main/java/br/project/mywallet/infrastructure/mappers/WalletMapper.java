package br.project.mywallet.infrastructure.mappers;

import br.project.mywallet.application.dto.WalletDTO;
import br.project.mywallet.domain.model.Wallet;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring", uses = {MonthMapper.class, CreditCardMapper.class, WalletYearMapper.class})
public interface WalletMapper {
    WalletDTO toDTO(Wallet wallet);

    @Mapping(target = "years", ignore = true)
    @Mapping(target = "months", ignore = true)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "uuid", ignore = true)
    @Mapping(target = "owner", ignore = true)
    @Mapping(target = "recurringTransactions", ignore = true)
    @Mapping(target = "creditCards", ignore = true)
    Wallet toEntity(WalletDTO dto);
}
