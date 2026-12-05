package br.project.mywallet.infrastructure.mappers;

import br.project.mywallet.application.dto.CreditCardDTO;
import br.project.mywallet.application.dto.CreditCardInvoiceDTO;
import br.project.mywallet.domain.model.CreditCard;
import br.project.mywallet.domain.model.CreditCardInvoice;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring", uses = TransactionMapper.class)
public interface CreditCardMapper {
    @Mapping(target = "wallet.years", ignore = true)
    @Mapping(target = "wallet.months", ignore = true)
    @Mapping(target = "wallet.creditCards", ignore = true)
    CreditCardDTO toDTO(CreditCard card);

    @Mapping(target = "uuid", ignore = true)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "wallet", ignore = true)
    @Mapping(target = "transactions", ignore = true)
    @Mapping(target = "closingDaysBeforePayment", ignore = true)
    @Mapping(target = "usedLimit", ignore = true)
    @Mapping(target = "availableLimit", ignore = true)
    CreditCard toEntity(CreditCardDTO dto);

    @Mapping(target = "uuid", expression = "java(invoice.getCreditCard() == null ? null : invoice.getUuid())")
    CreditCardInvoiceDTO toDTO(CreditCardInvoice invoice);
}
