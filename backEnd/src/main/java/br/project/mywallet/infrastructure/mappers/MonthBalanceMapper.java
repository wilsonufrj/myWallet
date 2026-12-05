package br.project.mywallet.infrastructure.mappers;

import br.project.mywallet.application.dto.MonthBalanceDTO;
import br.project.mywallet.domain.model.MonthBalance;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface MonthBalanceMapper {
    MonthBalanceDTO toDTO(MonthBalance balance);
}
