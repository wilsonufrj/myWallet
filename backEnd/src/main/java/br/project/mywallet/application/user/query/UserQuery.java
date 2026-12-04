package br.project.mywallet.application.user.query;

import java.util.UUID;
import br.project.mywallet.application.dto.UserDTO;
import br.project.mywallet.domain.model.User;
import br.project.mywallet.infrastructure.mappers.UserMapper;
import br.project.mywallet.infrastructure.persistence.IUserRepository;
import br.project.mywallet.presentation.exception.ResourceNotFoundException;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class UserQuery {
    private final IUserRepository repository;
    private final UserMapper mapper;

    public UserQuery(IUserRepository repository, UserMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    public User getByUuid(UUID uuid) {
        return repository.findByUuid(uuid)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + uuid));
    }

    public UserDTO findByUuid(UUID uuid) {
        return mapper.toDTO(getByUuid(uuid));
    }

    public List<UserDTO> findAll() {
        return repository.findAll().stream().map(mapper::toDTO).toList();
    }
}
