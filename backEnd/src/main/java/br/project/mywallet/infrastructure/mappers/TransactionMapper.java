package br.project.mywallet.infrastructure.mappers;

import br.project.mywallet.application.dto.TransactionDTO;
import br.project.mywallet.domain.model.Transaction;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface TransactionMapper {
    @Mapping(target = "month.transactions", ignore = true)
    @Mapping(target = "month.wallet.years", ignore = true)
    @Mapping(target = "month.wallet.months", ignore = true)
    @Mapping(target = "month.wallet.creditCards", ignore = true)
    @Mapping(target = "recurringTransactionUuid", source = "recurringOccurrence.recurringTransaction.uuid")
    @Mapping(target = "creditCardUuid", source = "creditCard.uuid")
    @Mapping(target = "month.walletYearUuid", source = "month.walletYear.uuid")
    TransactionDTO toDTO(Transaction transaction);

    @Mapping(target = "creditCardInvoice", ignore = true)
    @Mapping(target = "paymentInvoice", ignore = true)
    @Mapping(target = "month", ignore = true)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "uuid", ignore = true)
    @Mapping(target = "recurringCategory", ignore = true)
    @Mapping(target = "recurringOccurrence", ignore = true)
    @Mapping(target = "creditCard", ignore = true)
    @Mapping(target = "installmentNumber", ignore = true)
    @Mapping(target = "installmentGroupUuid", ignore = true)
    Transaction toEntity(TransactionDTO dto);
}
