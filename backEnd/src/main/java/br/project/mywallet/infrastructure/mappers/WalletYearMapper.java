package br.project.mywallet.infrastructure.mappers;

import br.project.mywallet.application.dto.WalletYearDTO;
import br.project.mywallet.domain.model.WalletYear;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.AfterMapping;
import org.mapstruct.MappingTarget;

@Mapper(componentModel = "spring", uses = MonthMapper.class)
public interface WalletYearMapper {
    @Mapping(target = "wallet.months", ignore = true)
    @Mapping(target = "wallet.years", ignore = true)
    @Mapping(target = "wallet.creditCards", ignore = true)
    WalletYearDTO toDTO(WalletYear year);

    @AfterMapping
    default void orderMonths(@MappingTarget WalletYearDTO dto) {
        if (dto.getMonths() != null) {
            dto.getMonths().sort(java.util.Comparator.comparing(month ->
                    java.time.Month.valueOf(month.getName()).getValue()));
        }
    }
}
