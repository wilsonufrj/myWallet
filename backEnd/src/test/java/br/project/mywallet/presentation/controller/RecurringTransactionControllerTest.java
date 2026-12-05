package br.project.mywallet.presentation.controller;

import br.project.mywallet.application.dto.CloneRecurringTransactionsRequest;
import br.project.mywallet.application.recurringtransaction.query.RecurringTransactionQuery;
import br.project.mywallet.application.recurringtransaction.usecase.CloneRecurringTransactionsUseCase;
import br.project.mywallet.application.recurringtransaction.usecase.RecurringTransactionUseCase;
import br.project.mywallet.infrastructure.config.SecurityConfig;
import br.project.mywallet.infrastructure.mappers.RecurringTransactionMapper;
import br.project.mywallet.infrastructure.persistence.IUserRepository;
import br.project.mywallet.infrastructure.security.SecurityProblemWriter;
import br.project.mywallet.presentation.exception.ResourceNotFoundException;
import br.project.mywallet.support.MapperConfig;
import br.project.mywallet.support.TestData;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(RecurringTransactionController.class)
@ContextConfiguration(classes = {RecurringTransactionController.class, GlobalExceptionHandler.class})
@Import({SecurityConfig.class, SecurityProblemWriter.class, MapperConfig.class})
@ActiveProfiles("dev")
class RecurringTransactionControllerTest {
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private RecurringTransactionMapper mapper;
    @MockitoBean private RecurringTransactionQuery query;
    @MockitoBean private RecurringTransactionUseCase useCase;
    @MockitoBean private CloneRecurringTransactionsUseCase cloneUseCase;
    @MockitoBean private IUserRepository users;

    @Test
    void cloneRecurringTransactions_WhenAuthenticated_ShouldReturnCopiesWithoutInternalIdsOrCycles() throws Exception {
        var source = TestData.recurring();
        var target = TestData.wallet();
        var copy = source.copyTo(target);
        target.getRecurringTransactions().add(copy);
        var request = new CloneRecurringTransactionsRequest(List.of(source.getUuid()), target.getUuid());
        when(cloneUseCase.cloneRecurringTransactions(request)).thenReturn(List.of(mapper.toDTO(copy)));
        mvc.perform(post("/api/recurring-transaction/clone").with(jwt()).contentType("application/json")
                        .content(json.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].uuid").value(copy.getUuid().toString()))
                .andExpect(jsonPath("$[0].wallet.uuid").value(target.getUuid().toString()))
                .andExpect(jsonPath("$[0].category").value("NON_NEGOTIABLE_LUXURY"))
                .andExpect(jsonPath("$[0].dayOfMonth").value(31))
                .andExpect(jsonPath("$[0].creditCardUuid").isEmpty())
                .andExpect(jsonPath("$..id").isEmpty())
                .andExpect(jsonPath("$..passwordHash").isEmpty());
        verify(cloneUseCase).cloneRecurringTransactions(request);
    }

    @Test
    void cloneRecurringTransactions_WithoutBearer_ShouldReturnUnauthorized() throws Exception {
        mvc.perform(post("/api/recurring-transaction/clone").contentType("application/json").content(validBody()))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(cloneUseCase);
    }

    @Test
    void cloneRecurringTransactions_WhenUuidIsMalformed_ShouldReturnBadRequest() throws Exception {
        mvc.perform(post("/api/recurring-transaction/clone").with(jwt()).contentType("application/json")
                        .content("{\"recurringTransactionUuids\":[\"invalid\"],\"targetWalletUuid\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cloneUseCase);
    }

    @Test
    void cloneRecurringTransactions_WhenInputIsInvalid_ShouldReturnBadRequest() throws Exception {
        when(cloneUseCase.cloneRecurringTransactions(any())).thenThrow(new IllegalArgumentException("Invalid selection"));
        mvc.perform(post("/api/recurring-transaction/clone").with(jwt()).contentType("application/json").content(validBody()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value("Invalid selection"));
    }

    @Test
    void cloneRecurringTransactions_WhenResourceIsMissingOrForeign_ShouldReturnNotFound() throws Exception {
        when(cloneUseCase.cloneRecurringTransactions(any())).thenThrow(new ResourceNotFoundException("Wallet not found"));
        mvc.perform(post("/api/recurring-transaction/clone").with(jwt()).contentType("application/json").content(validBody()))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.detail").value("Wallet not found"));
    }

    private String validBody() throws Exception {
        return json.writeValueAsString(new CloneRecurringTransactionsRequest(List.of(UUID.randomUUID()), UUID.randomUUID()));
    }
}
