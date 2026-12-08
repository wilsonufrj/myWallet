package br.project.mywallet.infrastructure.persistence;

import br.project.mywallet.domain.model.Wallet;
import br.project.mywallet.domain.model.User;
import br.project.mywallet.domain.model.Month;
import br.project.mywallet.domain.model.Transaction;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManagerFactory;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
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
class WalletPostgresTest extends br.project.mywallet.support.SecurityIntegrationSupport {
    @Autowired private MockMvc mvc;
    @Autowired private br.project.mywallet.application.user.usecase.UserUseCase users;
    @Autowired private br.project.mywallet.application.auth.AccessTokenIssuer issuer;
    @Autowired private org.springframework.web.context.WebApplicationContext context;

    @org.junit.jupiter.api.BeforeEach
    void authenticate() {
        var user = users.create(registration("wallet-" + UUID.randomUUID() + "@example.com"));
        String access = issuer.issue(user.getUuid()).accessToken();
        mvc = org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup(context)
                .apply(org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity())
                .defaultRequest(get("/").header("Authorization", "Bearer " + access)).build();
    }
    @Autowired private ObjectMapper mapper;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private EntityManagerFactory factory;

    @Test
    void fullFlow_ShouldUseUuidsWithoutExposingInternalIdsAndCascadeDeletion() throws Exception {
        assertEquals(Set.of(br.project.mywallet.domain.model.WalletYear.class, Wallet.class, Month.class, Transaction.class, User.class, br.project.mywallet.domain.model.RefreshToken.class, br.project.mywallet.domain.model.Goal.class, br.project.mywallet.domain.model.RecurringTransaction.class, br.project.mywallet.domain.model.RecurringOccurrence.class, br.project.mywallet.domain.model.CreditCard.class, br.project.mywallet.domain.model.CreditCardInvoice.class, br.project.mywallet.domain.model.FinancialAnalysis.class), factory.getMetamodel().getEntities()
                .stream().map(entity -> entity.getJavaType()).collect(Collectors.toSet()));
        UUID suppliedUuid = UUID.randomUUID();
        var wallet = mapper.readTree(mvc.perform(post("/api/wallet").contentType("application/json")
                .content(mapper.writeValueAsString(Map.of("uuid", suppliedUuid, "name", "Personal"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        UUID walletUuid = UUID.fromString(wallet.get("uuid").asText());
        assertNotEquals(suppliedUuid, walletUuid);
        UUID initialMonthUuid = UUID.fromString(wallet.get("months").get(0).get("uuid").asText());
        assertNotEquals(walletUuid, initialMonthUuid);
        assertNoInternalIds(wallet);

        var month = mapper.readTree(mvc.perform(post("/api/month").contentType("application/json")
                .content(mapper.writeValueAsString(Map.of("uuid", suppliedUuid, "name", "JANUARY", "year", 2028,
                        "wallet", Map.of("uuid", walletUuid)))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        UUID monthUuid = UUID.fromString(month.get("uuid").asText());
        assertNotEquals(suppliedUuid, monthUuid);
        assertNoInternalIds(month);
        var yearGraph = mapper.readTree(mvc.perform(get("/api/wallet/{uuid}", walletUuid))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        for (var candidate : yearGraph.get("months")) {
            if (candidate.get("year").asInt() == 2028 && candidate.get("name").asText().equals("FEBRUARY")) {
                mvc.perform(delete("/api/month/{uuid}", candidate.get("uuid").asText())).andExpect(status().isNoContent());
            }
        }
        mvc.perform(put("/api/month/{uuid}", monthUuid).contentType("application/json")
                .content(mapper.writeValueAsString(Map.of("uuid", suppliedUuid, "name", "FEBRUARY", "year", 2028,
                        "wallet", Map.of("uuid", walletUuid)))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.uuid").value(monthUuid.toString()));
        mvc.perform(get("/api/month/{uuid}", monthUuid)).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("FEBRUARY"));

        var payload = new java.util.HashMap<String, Object>(Map.of(
                "date", "2026-12-03", "description", "Grocery store", "amount", 120,
                "installments", 1, "income", false, "bank", "NUBANK",
                "paymentMethod", "PIX", "status", "UNPAID", "responsiblePerson", "Wilson",
                "transactionType", "DEBIT"));
        payload.put("month", Map.of("uuid", monthUuid));
        payload.put("uuid", suppliedUuid);
        var transaction = mapper.readTree(mvc.perform(post("/api/transaction").contentType("application/json")
                .content(mapper.writeValueAsString(payload))).andExpect(status().isOk())
                .andExpect(jsonPath("$.income").value(false))
                .andExpect(jsonPath("$.month.uuid").value(monthUuid.toString()))
                .andExpect(jsonPath("$.date").value("2026-12-03"))
                .andExpect(jsonPath("$.description").value("Grocery store"))
                .andExpect(jsonPath("$.amount").value(120.0))
                .andExpect(jsonPath("$.installments").value(1))
                .andExpect(jsonPath("$.paymentMethod").value("PIX"))
                .andExpect(jsonPath("$.status").value("UNPAID"))
                .andExpect(jsonPath("$.transactionType").value("DEBIT"))
                .andReturn().getResponse().getContentAsString());
        UUID transactionUuid = UUID.fromString(transaction.get("uuid").asText());
        assertNotEquals(suppliedUuid, transactionUuid);
        assertNoInternalIds(transaction);
        assertEquals("NUBANK", jdbc.queryForObject("SELECT bank FROM transaction WHERE uuid = ?", String.class, transactionUuid));
        payload.put("income", true);
        payload.put("responsiblePerson", "Gabrielle");
        mvc.perform(put("/api/transaction/{uuid}", transactionUuid).contentType("application/json")
                .content(mapper.writeValueAsString(payload))).andExpect(status().isOk())
                .andExpect(jsonPath("$.uuid").value(transactionUuid.toString()))
                .andExpect(jsonPath("$.income").value(true))
                .andExpect(jsonPath("$.responsiblePerson").value("Gabrielle"));
        mvc.perform(put("/api/wallet/{uuid}", walletUuid).contentType("application/json")
                .content(mapper.writeValueAsString(Map.of("uuid", suppliedUuid, "name", "Updated"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.uuid").value(walletUuid.toString()));
        var graph = mapper.readTree(mvc.perform(get("/api/wallet/{uuid}", walletUuid))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertNoInternalIds(graph);
        for (String resource : new String[]{"wallet", "month", "transaction"}) {
            var list = mapper.readTree(mvc.perform(get("/api/" + resource)).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString());
            assertNoInternalIds(list);
            mvc.perform(get("/api/" + resource + "/1")).andExpect(status().isBadRequest());
            mvc.perform(get("/api/" + resource + "/invalid-uuid")).andExpect(status().isBadRequest());
            mvc.perform(get("/api/" + resource + "/" + UUID.randomUUID())).andExpect(status().isNotFound());
        }
        payload.put("bank", "INVALID");
        mvc.perform(post("/api/transaction").contentType("application/json")
                .content(mapper.writeValueAsString(payload))).andExpect(status().isBadRequest());
        payload.put("bank", "ITAU");
        payload.put("month", Map.of("uuid", UUID.randomUUID()));
        mvc.perform(post("/api/transaction").contentType("application/json")
                .content(mapper.writeValueAsString(payload))).andExpect(status().isNotFound());
        payload.put("month", Map.of("id", 1));
        mvc.perform(post("/api/transaction").contentType("application/json")
                .content(mapper.writeValueAsString(payload))).andExpect(status().isBadRequest());
        payload.put("month", Map.of("uuid", "invalid-uuid"));
        mvc.perform(post("/api/transaction").contentType("application/json")
                .content(mapper.writeValueAsString(payload))).andExpect(status().isBadRequest());
        Long internalWalletId = jdbc.queryForObject("SELECT id FROM wallet WHERE uuid = ?", Long.class, walletUuid);
        mvc.perform(delete("/api/wallet/{uuid}", walletUuid)).andExpect(status().isNoContent());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM month WHERE wallet_id = ?", Integer.class, internalWalletId));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM transaction WHERE uuid = ?", Integer.class, transactionUuid));
        mvc.perform(get("/api/transaction/{uuid}", transactionUuid)).andExpect(status().isNotFound());
    }

    private void assertNoInternalIds(JsonNode node) {
        if (node.isObject()) {
            assertFalse(node.has("id"), node.toString());
        }
        node.forEach(this::assertNoInternalIds);
    }
}
