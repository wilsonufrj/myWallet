package br.project.mywallet.infrastructure.mappers;

import br.project.mywallet.application.dto.TransactionDTO;
import br.project.mywallet.domain.model.Transaction;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface TransactionMapper {
    @Mapping(target = "month.transactions", ignore = true)
    @Mapping(target = "month.wallet.months", ignore = true)
    TransactionDTO toDTO(Transaction transaction);

    @Mapping(target = "month", ignore = true)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "uuid", ignore = true)
    Transaction toEntity(TransactionDTO dto);
}
