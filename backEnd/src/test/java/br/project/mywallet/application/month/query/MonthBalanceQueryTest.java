package br.project.mywallet.application.month.query;

import br.project.mywallet.application.auth.CurrentUser;
import br.project.mywallet.infrastructure.mappers.MonthBalanceMapper;
import br.project.mywallet.infrastructure.persistence.IMonthRepository;
import br.project.mywallet.presentation.exception.ResourceNotFoundException;
import br.project.mywallet.support.TestData;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MonthBalanceQueryTest {
    @Mock private MonthQuery months;
    @Mock private IMonthRepository repository;
    @Mock private CurrentUser currentUser;
    private MonthBalanceQuery query;

    @BeforeEach
    void setUp() {
        query = new MonthBalanceQuery(months, repository, currentUser,
                Mappers.getMapper(MonthBalanceMapper.class));
    }

    @Test
    void findByMonthUuid_WhenNextMonthIsMissing_ShouldReturnForecastWithoutWriting() {
        var month = TestData.month();
        var owner = UUID.randomUUID();
        var wallet = month.getWallet().getUuid();
        when(months.getByUuid(month.getUuid())).thenReturn(month);
        when(currentUser.uuid()).thenReturn(owner);
        when(repository.findByWallet_UuidAndWallet_Owner_UuidAndNameAndYear(wallet, owner, "NOVEMBER", 2026))
                .thenReturn(Optional.empty());
        when(repository.findByWallet_UuidAndWallet_Owner_UuidAndNameAndYear(wallet, owner, "JANUARY", 2027))
                .thenReturn(Optional.empty());

        var result = query.findByMonthUuid(month.getUuid());
        assertEquals(month.getUuid(), result.monthUuid());
        assertEquals(new BigDecimal("0.00"), result.availableBalance());
        assertEquals(new BigDecimal("0.00"), result.nextMonth().projectedBalance());
        assertEquals(2027, result.nextMonth().year());
        assertEquals(1, result.nextMonth().month());
        verify(repository).findByWallet_UuidAndWallet_Owner_UuidAndNameAndYear(wallet, owner, "JANUARY", 2027);
        verify(repository).findByWallet_UuidAndWallet_Owner_UuidAndNameAndYear(wallet, owner, "NOVEMBER", 2026);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void findByMonthUuid_WhenMissingOrForeign_ShouldNotReadOtherWalletData() {
        var uuid = UUID.randomUUID();
        when(months.getByUuid(uuid)).thenThrow(new ResourceNotFoundException("Month not found"));
        assertThrows(ResourceNotFoundException.class, () -> query.findByMonthUuid(uuid));
        verifyNoInteractions(repository, currentUser);
    }
}
