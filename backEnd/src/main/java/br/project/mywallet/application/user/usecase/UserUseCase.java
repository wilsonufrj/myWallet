package br.project.mywallet.application.user.usecase;

import java.util.UUID;
import br.project.mywallet.application.auth.PasswordHasher;
import br.project.mywallet.application.dto.RegisterRequest;
import br.project.mywallet.presentation.exception.ConflictException;
import br.project.mywallet.application.dto.UserDTO;
import br.project.mywallet.application.user.query.UserQuery;
import br.project.mywallet.domain.model.User;
import br.project.mywallet.infrastructure.mappers.UserMapper;
import br.project.mywallet.infrastructure.persistence.IUserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class UserUseCase {
    private final IUserRepository repository;
    private final UserMapper mapper;
    private final UserQuery query;
    private final PasswordHasher passwordHasher;

    public UserUseCase(IUserRepository repository, UserMapper mapper, UserQuery query, PasswordHasher passwordHasher) {
        this.repository = repository;
        this.mapper = mapper;
        this.query = query;
        this.passwordHasher = passwordHasher;
    }

    public UserDTO create(RegisterRequest request) {
        User.validatePassword(request.password());
        User user = mapper.toEntity(new UserDTO(null, request.name(), request.email(), request.birthDate()));
        user.setUsername(request.username());
        user.validateRegistrationProfile();
        if (repository.existsByEmail(user.getEmail()) || repository.existsByUsername(user.getUsername())) {
            throw new ConflictException("Username or email is already registered");
        }
        user.setPasswordHash(passwordHasher.encode(request.password()));
        user.validate();
        return mapper.toDTO(repository.saveAndFlush(user));
    }

    public UserDTO update(UUID uuid, UserDTO dto) {
        User user = query.getByUuid(uuid);
        User changes = mapper.toEntity(dto);
        changes.validateProfile();
        if (repository.existsByEmailAndIdNot(changes.getEmail(), user.getId())) {
            throw new IllegalArgumentException("Email is already registered");
        }
        user.setName(changes.getName());
        user.setEmail(changes.getEmail());
        user.setBirthDate(changes.getBirthDate());
        return mapper.toDTO(repository.save(user));
    }

    public void delete(UUID uuid) {
        repository.delete(query.getByUuid(uuid));
    }
}
