package br.project.mywallet.infrastructure.mappers;

import br.project.mywallet.application.dto.FinancialSummaryDTO;
import br.project.mywallet.application.dto.YearBalanceDTO;
import br.project.mywallet.domain.model.FinancialSummary;
import br.project.mywallet.domain.model.YearBalance;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface FinancialSummaryMapper {
    FinancialSummaryDTO toDTO(FinancialSummary summary);
    YearBalanceDTO toDTO(YearBalance balance);
}
