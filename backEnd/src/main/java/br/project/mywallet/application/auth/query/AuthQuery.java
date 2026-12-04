package br.project.mywallet.application.auth.query;

import br.project.mywallet.application.auth.CurrentUser;
import br.project.mywallet.application.dto.UserDTO;
import br.project.mywallet.infrastructure.mappers.UserMapper;
import br.project.mywallet.infrastructure.persistence.IUserRepository;
import br.project.mywallet.presentation.exception.AuthenticationRequiredException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AuthQuery {
    private final CurrentUser currentUser;
    private final IUserRepository users;
    private final UserMapper mapper;
    public AuthQuery(CurrentUser currentUser, IUserRepository users, UserMapper mapper) {
        this.currentUser = currentUser; this.users = users; this.mapper = mapper;
    }
    public UserDTO me() {
        return mapper.toDTO(users.findByUuid(currentUser.uuid())
                .orElseThrow(() -> new AuthenticationRequiredException("Authentication is required")));
    }
}
