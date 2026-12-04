package br.project.mywallet.application.goal.usecase;

import br.project.mywallet.application.auth.CurrentUser;
import br.project.mywallet.application.goal.query.GoalQuery;
import br.project.mywallet.application.user.query.UserQuery;
import br.project.mywallet.application.wallet.query.WalletQuery;
import br.project.mywallet.domain.enums.GoalPeriod;
import br.project.mywallet.domain.enums.GoalStatus;
import br.project.mywallet.domain.model.Goal;
import br.project.mywallet.infrastructure.mappers.GoalMapper;
import br.project.mywallet.infrastructure.persistence.IGoalRepository;
import br.project.mywallet.presentation.exception.ResourceNotFoundException;
import br.project.mywallet.support.MapperConfig;
import br.project.mywallet.support.TestData;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@SpringJUnitConfig(MapperConfig.class)
@ExtendWith(MockitoExtension.class)
class GoalUseCaseTest {
    @Mock private IGoalRepository repository;
    @Mock private GoalQuery query;
    @Mock private WalletQuery walletQuery;
    @Mock private CurrentUser currentUser;
    @Mock private UserQuery users;
    @Autowired private GoalMapper mapper;
    private GoalUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new GoalUseCase(repository, mapper, query, walletQuery, currentUser, users);
        var owner = TestData.user();
        lenient().when(currentUser.uuid()).thenReturn(owner.getUuid());
        lenient().when(users.getByUuid(owner.getUuid())).thenReturn(owner);
    }

    @Test
    void create_ShouldSaveGoalWithOptionalWallet() {
        var wallet = TestData.wallet();
        var dto = mapper.toDTO(TestData.goal());
        dto.setPeriod(GoalPeriod.Q1);
        dto.setWalletUuid(wallet.getUuid());
        when(walletQuery.getByUuid(wallet.getUuid())).thenReturn(wallet);
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var created = useCase.create(dto);
        var captor = ArgumentCaptor.forClass(Goal.class);
        verify(repository).save(captor.capture());

        assertNull(captor.getValue().getId());
        assertNotNull(captor.getValue().getUuid());
        assertEquals(GoalPeriod.Q1, captor.getValue().getPeriod());
        assertSame(wallet, captor.getValue().getWallet());
        assertEquals(wallet.getUuid(), created.getWalletUuid());
        assertEquals(wallet.getName(), created.getWalletName());
    }

    @Test
    void create_WhenInvalid_ShouldThrowWithoutSaving() {
        var dto = mapper.toDTO(TestData.goal());
        dto.setTargetAmount(new BigDecimal("-10"));
        assertThrows(IllegalArgumentException.class, () -> useCase.create(dto));
        verifyNoInteractions(repository);
    }

    @Test
    void update_ShouldApplyChangesAndPreserveUuid() {
        var entity = TestData.goal();
        var originalUuid = entity.getUuid();
        var dto = mapper.toDTO(entity);
        dto.setTitle("Viagem internacional");
        dto.setPeriod(GoalPeriod.Q3);
        dto.setCurrentAmount(new BigDecimal("12000.00"));
        dto.setStatus(GoalStatus.COMPLETED);
        when(query.getByUuid(originalUuid)).thenReturn(entity);
        when(repository.save(entity)).thenReturn(entity);

        useCase.update(originalUuid, dto);
        assertEquals("Viagem internacional", entity.getTitle());
        assertEquals(GoalPeriod.Q3, entity.getPeriod());
        assertEquals(GoalStatus.COMPLETED, entity.getStatus());
        assertEquals(originalUuid, entity.getUuid());
        verify(repository).save(entity);
    }

    @Test
    void delete_WhenPresent_ShouldDeleteEntity() {
        var entity = TestData.goal();
        when(query.getByUuid(entity.getUuid())).thenReturn(entity);
        useCase.delete(entity.getUuid());
        verify(repository).delete(entity);
    }

    @Test
    void delete_WhenMissing_ShouldThrowException() {
        UUID missing = UUID.fromString("00000000-0000-4000-8000-000000000099");
        when(query.getByUuid(missing)).thenThrow(new ResourceNotFoundException("Missing"));
        assertThrows(ResourceNotFoundException.class, () -> useCase.delete(missing));
        verifyNoInteractions(repository);
    }
}
