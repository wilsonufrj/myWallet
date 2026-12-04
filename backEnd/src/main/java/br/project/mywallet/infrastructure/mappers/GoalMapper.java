package br.project.mywallet.infrastructure.mappers;

import br.project.mywallet.application.dto.GoalDTO;
import br.project.mywallet.domain.model.Goal;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface GoalMapper {
    @Mapping(target = "walletUuid", source = "wallet.uuid")
    @Mapping(target = "walletName", source = "wallet.name")
    GoalDTO toDTO(Goal goal);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "uuid", ignore = true)
    @Mapping(target = "owner", ignore = true)
    @Mapping(target = "wallet", ignore = true)
    Goal toEntity(GoalDTO dto);
}
