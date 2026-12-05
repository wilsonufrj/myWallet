package br.project.mywallet.presentation.controller;

import br.project.mywallet.application.creditcard.query.CreditCardQuery;
import br.project.mywallet.application.month.query.MonthBalanceQuery;
import br.project.mywallet.application.month.query.MonthQuery;
import br.project.mywallet.application.month.usecase.MonthUseCase;
import br.project.mywallet.domain.model.MonthBalance;
import br.project.mywallet.infrastructure.config.SecurityConfig;
import br.project.mywallet.infrastructure.mappers.MonthBalanceMapper;
import br.project.mywallet.infrastructure.persistence.IUserRepository;
import br.project.mywallet.infrastructure.security.SecurityProblemWriter;
import br.project.mywallet.presentation.exception.ResourceNotFoundException;
import br.project.mywallet.support.TestData;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(MonthController.class)
@ContextConfiguration(classes = {MonthController.class, GlobalExceptionHandler.class})
@Import({SecurityConfig.class, SecurityProblemWriter.class})
@ActiveProfiles("dev")
class MonthBalanceControllerTest {
    @Autowired private MockMvc mvc;
    @MockBean private MonthQuery months;
    @MockBean private MonthUseCase useCase;
    @MockBean private CreditCardQuery cards;
    @MockBean private MonthBalanceQuery balances;
    @MockBean private IUserRepository users;

    @Test
    void findBalance_WhenAuthenticated_ShouldReturnAmountsAndForecastWithoutInternalIds() throws Exception {
        var month = TestData.month();
        var dto = Mappers.getMapper(MonthBalanceMapper.class).toDTO(MonthBalance.calculate(null, month, null));
        when(balances.findByMonthUuid(month.getUuid())).thenReturn(dto);
        mvc.perform(get("/api/month/{uuid}/balance", month.getUuid()).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.monthUuid").value(month.getUuid().toString()))
                .andExpect(jsonPath("$.debitExpenseTotal").value(0))
                .andExpect(jsonPath("$.creditExpenseTotal").value(0))
                .andExpect(jsonPath("$.availableBalance").value(0))
                .andExpect(jsonPath("$.nextMonth.year").value(2027))
                .andExpect(jsonPath("$.nextMonth.month").value(1))
                .andExpect(jsonPath("$..id").isEmpty());
    }

    @Test
    void findBalance_WithoutBearer_ShouldReturnUnauthorized() throws Exception {
        mvc.perform(get("/api/month/{uuid}/balance", UUID.randomUUID())).andExpect(status().isUnauthorized());
        verifyNoInteractions(balances);
    }

    @Test
    void findBalance_WhenUuidIsMalformed_ShouldReturnBadRequest() throws Exception {
        mvc.perform(get("/api/month/invalid/balance").with(jwt())).andExpect(status().isBadRequest());
        verifyNoInteractions(balances);
    }

    @Test
    void findBalance_WhenMissingOrForeign_ShouldReturnNotFound() throws Exception {
        var uuid = UUID.randomUUID();
        when(balances.findByMonthUuid(uuid)).thenThrow(new ResourceNotFoundException("Month not found"));
        mvc.perform(get("/api/month/{uuid}/balance", uuid).with(jwt())).andExpect(status().isNotFound());
    }
}
