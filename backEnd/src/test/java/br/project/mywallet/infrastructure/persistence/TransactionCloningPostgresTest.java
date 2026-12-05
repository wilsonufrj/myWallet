package br.project.mywallet.infrastructure.persistence;

import br.project.mywallet.application.auth.AccessTokenIssuer;
import br.project.mywallet.application.dto.CloneTransactionsRequest;
import br.project.mywallet.application.dto.MonthDTO;
import br.project.mywallet.application.dto.TransactionDTO;
import br.project.mywallet.application.user.usecase.UserUseCase;
import br.project.mywallet.domain.enums.Bank;
import br.project.mywallet.domain.enums.PaymentMethod;
import br.project.mywallet.domain.enums.Status;
import br.project.mywallet.domain.enums.TransactionType;
import br.project.mywallet.support.SecurityIntegrationSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=${MYWALLET_TEST_DATABASE_URL}",
        "spring.datasource.username=${MYWALLET_TEST_DATABASE_USER:postgres}",
        "spring.datasource.password=${MYWALLET_TEST_DATABASE_PASSWORD:}",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "MYWALLET_TEST_DATABASE_URL", matches = ".+")
class TransactionCloningPostgresTest extends SecurityIntegrationSupport {
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private UserUseCase users;
    @Autowired private AccessTokenIssuer issuer;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void cloneTransactions_ShouldPersistIndependentCopiesAndKeepOriginals() throws Exception {
        String token = token();
        UUID sourceMonth = createMonth(token);
        UUID targetMonth = createMonth(token);
        UUID source = createTransaction(token, sourceMonth);
        var response = cloneTransactions(token, List.of(source), targetMonth)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].month.uuid").value(targetMonth.toString()))
                .andExpect(jsonPath("$..id").isEmpty())
                .andReturn().getResponse().getContentAsString();
        UUID copy = UUID.fromString(json.readTree(response).get(0).get("uuid").asText());
        assertNotEquals(source, copy);
        assertEquals(sourceMonth, jdbc.queryForObject(
                "select m.uuid from transaction t join month m on t.month_id = m.id where t.uuid = ?", UUID.class, source));
        assertEquals(targetMonth, jdbc.queryForObject(
                "select m.uuid from transaction t join month m on t.month_id = m.id where t.uuid = ?", UUID.class, copy));
        assertEquals(1, transactionCount(targetMonth));
        mvc.perform(delete("/api/transaction/{uuid}", copy).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/transaction/{uuid}", source).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void cloneTransactions_WhenAnyResourceIsForeignOrMissing_ShouldRejectWholeBatch() throws Exception {
        String firstUser = token();
        String secondUser = token();
        UUID ownMonth = createMonth(firstUser);
        UUID targetMonth = createMonth(firstUser);
        UUID foreignMonth = createMonth(secondUser);
        UUID ownTransaction = createTransaction(firstUser, ownMonth);
        UUID foreignTransaction = createTransaction(secondUser, foreignMonth);
        cloneTransactions(firstUser, List.of(ownTransaction, foreignTransaction), targetMonth)
                .andExpect(status().isNotFound());
        cloneTransactions(firstUser, List.of(ownTransaction, UUID.randomUUID()), targetMonth)
                .andExpect(status().isNotFound());
        cloneTransactions(firstUser, List.of(ownTransaction), foreignMonth)
                .andExpect(status().isNotFound());
        cloneTransactions(firstUser, List.of(ownTransaction), ownMonth)
                .andExpect(status().isBadRequest());
        cloneTransactions(secondUser, List.of(ownTransaction), foreignMonth)
                .andExpect(status().isNotFound());
        assertEquals(0, transactionCount(targetMonth));
        assertEquals(1, transactionCount(ownMonth));
        assertEquals(1, transactionCount(foreignMonth));
    }

    private String token() {
        return issuer.issue(users.create(registration(UUID.randomUUID() + "@example.com")).getUuid()).accessToken();
    }

    private UUID createMonth(String token) throws Exception {
        JsonNode wallet = json.readTree(mvc.perform(post("/api/wallet").header("Authorization", "Bearer " + token)
                        .contentType("application/json").content("{\"name\":\"Cloning test\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        return UUID.fromString(wallet.get("months").get(0).get("uuid").asText());
    }

    private UUID createTransaction(String token, UUID month) throws Exception {
        var dto = new TransactionDTO(null, LocalDate.of(2026, 12, 3), "Cloning test",
                new BigDecimal("120.00"), 1, Bank.NUBANK, PaymentMethod.PIX,
                Status.PAID, "Ana", null, TransactionType.DEBIT, false);
        dto.setMonth(new MonthDTO());
        dto.getMonth().setUuid(month);
        return UUID.fromString(json.readTree(mvc.perform(post("/api/transaction")
                        .header("Authorization", "Bearer " + token).contentType("application/json")
                        .content(json.writeValueAsString(dto)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("uuid").asText());
    }

    private ResultActions cloneTransactions(String token, List<UUID> sources, UUID target) throws Exception {
        return mvc.perform(post("/api/transaction/clone").header("Authorization", "Bearer " + token)
                .contentType("application/json").content(json.writeValueAsString(new CloneTransactionsRequest(sources, target))));
    }

    private int transactionCount(UUID month) {
        return jdbc.queryForObject("select count(*) from transaction t join month m on t.month_id = m.id where m.uuid = ?",
                Integer.class, month);
    }
}
