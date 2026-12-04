package br.project.mywallet.infrastructure.mappers;

import br.project.mywallet.application.dto.UserDTO;
import br.project.mywallet.domain.model.User;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface UserMapper {
    UserDTO toDTO(User user);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "uuid", ignore = true)
    @Mapping(target = "passwordHash", ignore = true)
    User toEntity(UserDTO dto);
}
