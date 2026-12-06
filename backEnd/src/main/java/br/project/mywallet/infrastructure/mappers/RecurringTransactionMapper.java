package br.project.mywallet.infrastructure.mappers;

import br.project.mywallet.application.dto.RecurringTransactionDTO;
import br.project.mywallet.domain.model.RecurringTransaction;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

@Mapper(componentModel = "spring")
public interface RecurringTransactionMapper {
    @Mapping(target = "wallet.years", ignore = true)
    @Mapping(target = "wallet.months", ignore = true)
    @Mapping(target = "wallet.creditCards", ignore = true)
    @Mapping(target = "creditCardUuid", source = "creditCard.uuid")
    RecurringTransactionDTO toDTO(RecurringTransaction entity);

    @Mapping(target = "startMonth", ignore = true)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "uuid", ignore = true)
    @Mapping(target = "wallet", ignore = true)
    @Mapping(target = "active", ignore = true)
    @Mapping(target = "creditCard", ignore = true)
    RecurringTransaction toEntity(RecurringTransactionDTO dto);

    @Mapping(target = "startMonth", ignore = true)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "uuid", ignore = true)
    @Mapping(target = "wallet", ignore = true)
    @Mapping(target = "active", ignore = true)
    @Mapping(target = "creditCard", ignore = true)
    void update(RecurringTransactionDTO dto, @MappingTarget RecurringTransaction entity);
}
