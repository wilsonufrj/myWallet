package br.project.mywallet.infrastructure.mappers;

import br.project.mywallet.application.dto.FinancialAdviceDTO;
import br.project.mywallet.domain.model.FinancialAdvice;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface FinancialAdviceMapper {
    FinancialAdvice toDomain(FinancialAdviceDTO advice);
    FinancialAdviceDTO toDTO(FinancialAdvice advice);
}
