package br.project.mywallet.infrastructure.mappers;

import br.project.mywallet.application.dto.MonthDTO;
import br.project.mywallet.domain.model.Month;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring", uses = TransactionMapper.class)
public interface MonthMapper {
    @Mapping(target = "wallet.years", ignore = true)
    @Mapping(target = "wallet.months", ignore = true)
    @Mapping(target = "wallet.creditCards", ignore = true)
    @Mapping(target = "walletYearUuid", source = "walletYear.uuid")
    MonthDTO toDTO(Month month);

    @Mapping(target = "walletYear", ignore = true)
    @Mapping(target = "wallet", ignore = true)
    @Mapping(target = "transactions", ignore = true)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "uuid", ignore = true)
    @Mapping(target = "recurringOccurrences", ignore = true)
    Month toEntity(MonthDTO dto);
}
