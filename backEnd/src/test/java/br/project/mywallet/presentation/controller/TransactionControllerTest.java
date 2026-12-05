package br.project.mywallet.presentation.controller;

import br.project.mywallet.application.dto.CloneTransactionsRequest;
import br.project.mywallet.application.transactions.query.TransactionQuery;
import br.project.mywallet.application.transactions.usecase.CloneTransactionsUseCase;
import br.project.mywallet.application.transactions.usecase.TransactionUseCase;
import br.project.mywallet.infrastructure.config.SecurityConfig;
import br.project.mywallet.infrastructure.mappers.TransactionMapper;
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
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(TransactionController.class)
@ContextConfiguration(classes = {TransactionController.class, GlobalExceptionHandler.class})
@Import({SecurityConfig.class, SecurityProblemWriter.class, MapperConfig.class})
@ActiveProfiles("dev")
class TransactionControllerTest {
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private TransactionMapper mapper;
    @MockBean private TransactionQuery query;
    @MockBean private TransactionUseCase useCase;
    @MockBean private CloneTransactionsUseCase cloneUseCase;
    @MockBean private IUserRepository users;

    @Test
    void cloneTransactions_WhenAuthenticated_ShouldReturnCopiesWithoutInternalIdsOrCycles() throws Exception {
        var source = TestData.transaction();
        var target = TestData.month();
        var copy = source.copyTo(target);
        target.getTransactions().add(copy);
        target.getWallet().getMonths().add(target);
        var request = new CloneTransactionsRequest(List.of(source.getUuid()), target.getUuid());
        when(cloneUseCase.cloneTransactions(request)).thenReturn(List.of(mapper.toDTO(copy)));

        mvc.perform(post("/api/transaction/clone").with(jwt())
                        .contentType("application/json").content(json.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].uuid").value(copy.getUuid().toString()))
                .andExpect(jsonPath("$[0].month.uuid").value(target.getUuid().toString()))
                .andExpect(jsonPath("$[0].amount").value(120.00))
                .andExpect(jsonPath("$..id").isEmpty())
                .andExpect(jsonPath("$..passwordHash").isEmpty());
        verify(cloneUseCase).cloneTransactions(request);
    }

    @Test
    void cloneTransactions_WithoutBearer_ShouldReturnUnauthorized() throws Exception {
        mvc.perform(post("/api/transaction/clone").contentType("application/json")
                        .content(validBody()))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(cloneUseCase);
    }

    @Test
    void cloneTransactions_WhenUuidIsMalformed_ShouldReturnBadRequest() throws Exception {
        mvc.perform(post("/api/transaction/clone").with(jwt()).contentType("application/json")
                        .content("{\"transactionUuids\":[\"invalid\"],\"targetMonthUuid\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cloneUseCase);
    }

    @Test
    void cloneTransactions_WhenInputIsInvalid_ShouldReturnBadRequest() throws Exception {
        when(cloneUseCase.cloneTransactions(any())).thenThrow(new IllegalArgumentException("Invalid selection"));
        mvc.perform(post("/api/transaction/clone").with(jwt()).contentType("application/json")
                        .content(validBody()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Invalid selection"));
    }

    @Test
    void cloneTransactions_WhenResourceIsMissingOrForeign_ShouldReturnNotFound() throws Exception {
        when(cloneUseCase.cloneTransactions(any())).thenThrow(new ResourceNotFoundException("Month not found"));
        mvc.perform(post("/api/transaction/clone").with(jwt()).contentType("application/json")
                        .content(validBody()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Month not found"));
    }

    private String validBody() throws Exception {
        return json.writeValueAsString(new CloneTransactionsRequest(List.of(UUID.randomUUID()), UUID.randomUUID()));
    }
}
