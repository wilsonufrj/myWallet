package br.project.mywallet.infrastructure.persistence;

import java.util.Optional;
import java.util.UUID;
import br.project.mywallet.domain.model.User;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IUserRepository extends JpaRepository<User, Long> {
    Optional<User> findByUuid(UUID uuid);
    boolean existsByEmailAndIdNot(String email, Long id);

    Optional<User> findByUsername(String username);
    boolean existsByUsername(String username);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select u from User u where u.id = (select t.user.id from RefreshToken t where t.tokenHash = :hash)")
    Optional<User> lockRefreshOwner(@org.springframework.data.repository.query.Param("hash") String hash);

    boolean existsByEmail(String email);
}
