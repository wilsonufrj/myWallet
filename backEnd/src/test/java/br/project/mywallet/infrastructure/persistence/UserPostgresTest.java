package br.project.mywallet.infrastructure.persistence;

import java.util.UUID;
import br.project.mywallet.application.dto.UserDTO;
import br.project.mywallet.application.dto.RegisterRequest;
import br.project.mywallet.application.user.query.UserQuery;
import br.project.mywallet.application.user.usecase.UserUseCase;
import br.project.mywallet.domain.model.User;
import br.project.mywallet.presentation.exception.ResourceNotFoundException;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.datasource.url=${MYWALLET_TEST_DATABASE_URL}",
        "spring.datasource.username=${MYWALLET_TEST_DATABASE_USER:postgres}",
        "spring.datasource.password=${MYWALLET_TEST_DATABASE_PASSWORD:}",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true"
})
@ActiveProfiles("test")
@Transactional
@EnabledIfEnvironmentVariable(named = "MYWALLET_TEST_DATABASE_URL", matches = ".+")
class UserPostgresTest extends br.project.mywallet.support.SecurityIntegrationSupport {
    @Autowired private UserUseCase useCase;
    @Autowired private UserQuery query;
    @Autowired private IUserRepository repository;
    @Autowired private EntityManager entityManager;

    @Test
    void fullFlow_ShouldPersistUpdateQueryAndDeleteProfile() {
        var created = useCase.create(new RegisterRequest("ana", "Ana", " ANA@example.com ", PASSWORD, LocalDate.of(1990, 1, 15)));
        assertNotNull(created.getUuid());
        entityManager.flush();
        entityManager.clear();
        var persisted = query.findByUuid(created.getUuid());
        assertEquals("Ana", persisted.getName());
        assertEquals("ana@example.com", persisted.getEmail());
        assertEquals(LocalDate.of(1990, 1, 15), persisted.getBirthDate());
        assertTrue(query.findAll().stream().anyMatch(user -> user.getUuid().equals(created.getUuid())));
        useCase.update(created.getUuid(), new UserDTO(null, "Anne", " ANNE@Example.COM ", null));
        entityManager.flush();
        entityManager.clear();
        assertEquals("Anne", query.findByUuid(created.getUuid()).getName());
        assertEquals("anne@example.com", query.findByUuid(created.getUuid()).getEmail());
        assertNull(query.findByUuid(created.getUuid()).getBirthDate());
        useCase.delete(created.getUuid());
        entityManager.flush();
        entityManager.clear();
        assertThrows(ResourceNotFoundException.class, () -> query.findByUuid(created.getUuid()));
    }

    @Test
    void create_WhenEmailDiffersOnlyByCaseOrPadding_ShouldRejectDuplicate() {
        useCase.create(registration("ana@example.com"));
        assertThrows(br.project.mywallet.presentation.exception.ConflictException.class,
                () -> useCase.create(registration(" ANA@EXAMPLE.COM ")));
    }

    @Test
    void persist_WhenEmailAlreadyExists_ShouldEnforceDatabaseConstraint() {
        var first = new User(null, "Ana", "ana@example.com", null);
        first.setUsername("ana"); first.setPasswordHash("{bcrypt}test-only");
        repository.saveAndFlush(first);
        assertThrows(DataIntegrityViolationException.class,
                () -> {
                    var second = new User(null, "Other", "ANA@EXAMPLE.COM", null);
                    second.setUsername("other"); second.setPasswordHash("{bcrypt}test-only");
                    repository.saveAndFlush(second);
                });
    }

    @Test
    void update_WhenEmailBelongsToAnotherUser_ShouldRejectBeforeFlushingChanges() {
        var first = useCase.create(registration("ana@example.com"));
        var second = useCase.create(registration("anne@example.com"));
        assertThrows(IllegalArgumentException.class,
                () -> useCase.update(second.getUuid(), new UserDTO(null, "Anne", first.getEmail(), null)));
        assertEquals("anne@example.com", repository.findByUuid(second.getUuid()).orElseThrow().getEmail());
    }
}
