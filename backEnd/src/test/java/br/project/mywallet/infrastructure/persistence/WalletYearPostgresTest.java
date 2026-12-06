package br.project.mywallet.infrastructure.persistence;

import br.project.mywallet.application.auth.AccessTokenIssuer;
import br.project.mywallet.application.month.query.FinancialCalendar;
import br.project.mywallet.application.user.usecase.UserUseCase;
import br.project.mywallet.support.SecurityIntegrationSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=${MYWALLET_TEST_DATABASE_URL}",
        "spring.datasource.username=${MYWALLET_TEST_DATABASE_USER:postgres}",
        "spring.datasource.password=${MYWALLET_TEST_DATABASE_PASSWORD:}",
        "spring.jpa.hibernate.ddl-auto=validate", "spring.flyway.enabled=true", "spring.jpa.open-in-view=false"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "MYWALLET_TEST_DATABASE_URL", matches = ".+")
class WalletYearPostgresTest extends SecurityIntegrationSupport {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired UserUseCase users;
    @Autowired AccessTokenIssuer issuer;
    @MockitoBean FinancialCalendar calendar;
    String owner;
    JsonNode wallet;

    @BeforeEach
    void setUp() throws Exception {
        when(calendar.currentMonth()).thenReturn(YearMonth.of(2026, 6));
        when(calendar.today()).thenReturn(YearMonth.of(2026, 6).atDay(15));
        owner = token();
        wallet = send(post("/api/wallet"), Map.of("name", "Projection"));
    }

    private String token() {
        var user = users.create(registration(UUID.randomUUID() + "@example.com"));
        return "Bearer " + issuer.issue(user.getUuid()).accessToken();
    }

    private JsonNode send(MockHttpServletRequestBuilder request, Object body) throws Exception {
        request.header("Authorization", owner);
        if (body != null) request.contentType("application/json").content(json.writeValueAsString(body));
        JsonNode result = json.readTree(mvc.perform(request).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertNoInternalIds(result);
        return result;
    }

    private void assertNoInternalIds(JsonNode node) {
        assertFalse(node.has("id"));
        node.forEach(this::assertNoInternalIds);
    }

    private Map<String, Object> year(int value) {
        return Map.of("year", value, "wallet", Map.of("uuid", wallet.get("uuid").asText()));
    }

    private JsonNode month(int year, String name) throws Exception {
        var current = send(get("/api/wallet/{uuid}", wallet.get("uuid").asText()), null);
        for (JsonNode candidate : current.get("months")) {
            if (candidate.get("year").asInt() == year && candidate.get("name").asText().equals(name)) return candidate;
        }
        throw new AssertionError("Month not found");
    }

    @Test
    void createWallet_ShouldGenerateTwoCompleteYearsAndExposeAcyclicUuidGraph() throws Exception {
        assertEquals(24, wallet.get("months").size());
        assertEquals(2, wallet.get("years").size());
        for (int i = 0; i < 2; i++) {
            var year = wallet.get("years").get(i);
            assertEquals(2026 + i, year.get("year").asInt());
            assertEquals(12, year.get("months").size());
            for (int m = 0; m < 12; m++) {
                var month = year.get("months").get(m);
                assertEquals(java.time.Month.of(m + 1).name(), month.get("name").asText());
                assertEquals(year.get("uuid"), month.get("walletYearUuid"));
                assertTrue(month.get("wallet").get("years").isNull());
            }
        }
        var years = send(get("/api/wallet-year").param("walletUuid", wallet.get("uuid").asText()), null);
        assertEquals(2, years.size());
        send(get("/api/wallet-year/{uuid}", years.get(0).get("uuid").asText()), null);
        String walletUuid = wallet.get("uuid").asText();
        mvc.perform(delete("/api/wallet/{uuid}", walletUuid).header("Authorization", owner)).andExpect(status().isNoContent());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM wallet_year y JOIN wallet w ON w.id=y.wallet_id WHERE w.uuid=?::uuid",
                Integer.class, walletUuid));
    }

    @Test
    void createYearAndUpdateRecurring_ShouldPopulateEveryFutureMonthAndPreservePastSnapshots() throws Exception {
        var body = new HashMap<String, Object>(Map.of("wallet", Map.of("uuid", wallet.get("uuid").asText()),
                "description", "Rent", "amount", 40, "category", "FIXED_EXPENSE", "dayOfMonth", 31,
                "bank", "NUBANK", "paymentMethod", "PIX", "transactionType", "DEBIT", "responsiblePerson", "Ana"));
        var rule = send(post("/api/recurring-transaction"), body);
        var year = send(post("/api/wallet-year"), year(2028));
        assertEquals(12, year.get("months").size());
        for (JsonNode m : year.get("months")) assertEquals(1, m.get("transactions").size());
        assertEquals("2028-02-29", year.get("months").get(1).get("transactions").get(0).get("date").asText());
        String juneUuid = month(2026, "JUNE").get("transactions").get(0).get("uuid").asText();
        String julyUuid = month(2026, "JULY").get("transactions").get(0).get("uuid").asText();
        when(calendar.currentMonth()).thenReturn(YearMonth.of(2026, 7));
        when(calendar.today()).thenReturn(YearMonth.of(2026, 7).atDay(1));
        body.put("amount", 60);
        send(put("/api/recurring-transaction/{uuid}", rule.get("uuid").asText()), body);
        assertEquals(new BigDecimal("40.00"), jdbc.queryForObject("SELECT amount FROM transaction WHERE uuid=?::uuid", BigDecimal.class, juneUuid));
        assertEquals(new BigDecimal("60.00"), jdbc.queryForObject("SELECT amount FROM transaction WHERE uuid=?::uuid", BigDecimal.class, julyUuid));
        assertTrue(month(2026, "MAY").get("transactions").isEmpty());
        for (JsonNode m : send(get("/api/wallet-year/{uuid}", year.get("uuid").asText()), null).get("months")) {
            assertEquals(60, m.get("transactions").get(0).get("amount").asInt());
        }
        mvc.perform(post("/api/wallet-year").header("Authorization", owner).contentType("application/json")
                .content(json.writeValueAsString(year(2028)))).andExpect(status().isConflict());
    }

    @Test
    void createPastYearOrMonth_ShouldNotGenerateBeforeRecurringRegistration() throws Exception {
        send(post("/api/recurring-transaction"), Map.of("wallet", Map.of("uuid", wallet.get("uuid").asText()),
                "description", "Rent", "amount", 40, "category", "FIXED_EXPENSE", "dayOfMonth", 31,
                "bank", "NUBANK", "paymentMethod", "PIX", "transactionType", "DEBIT", "responsiblePerson", "Ana"));

        var pastYear = send(post("/api/wallet-year"), year(2024));
        for (var m : pastYear.get("months")) assertTrue(m.get("transactions").isEmpty());

        send(post("/api/month"), Map.of("name", "FEBRUARY", "year", 2025,
                "wallet", Map.of("uuid", wallet.get("uuid").asText())));
        for (var m : send(get("/api/wallet/{uuid}", wallet.get("uuid").asText()), null).get("months")) {
            if (m.get("year").asInt() == 2025) assertTrue(m.get("transactions").isEmpty());
        }
        var futureYear = send(post("/api/wallet-year"), year(2028));
        for (var m : futureYear.get("months")) assertEquals(1, m.get("transactions").size());
        assertEquals("2028-02-29", futureYear.get("months").get(1).get("transactions").get(0).get("date").asText());
    }

    @Test
    void createInstallmentTransaction_ShouldCompleteNextYearWithRecurringAndStopAtLastInstallment() throws Exception {
        send(post("/api/recurring-transaction"), Map.of("wallet", Map.of("uuid", wallet.get("uuid").asText()),
                "description", "Rent", "amount", 40, "category", "FIXED_EXPENSE", "dayOfMonth", 31,
                "bank", "NUBANK", "paymentMethod", "PIX", "transactionType", "DEBIT", "responsiblePerson", "Ana"));
        var body = new HashMap<String, Object>();
        body.put("date", "2027-12-31");
        body.put("description", "Furniture");
        body.put("amount", new BigDecimal("300.01"));
        body.put("installments", 3);
        body.put("income", false);
        body.put("bank", "NUBANK");
        body.put("paymentMethod", "PIX");
        body.put("status", "PAID");
        body.put("responsiblePerson", "Ana");
        body.put("transactionType", "DEBIT");
        body.put("month", Map.of("uuid", month(2027, "DECEMBER").get("uuid").asText()));

        var first = send(post("/api/transaction"), body);

        assertEquals(new BigDecimal("100.01"), first.get("amount").decimalValue());
        assertEquals(1, first.get("installmentNumber").asInt());
        assertEquals("PAID", first.get("status").asText());
        String group = first.get("installmentGroupUuid").asText();
        assertEquals(3, jdbc.queryForObject("SELECT count(*) FROM transaction WHERE installment_group_uuid=?::uuid", Integer.class, group));
        assertEquals(new BigDecimal("300.01"), jdbc.queryForObject(
                "SELECT sum(amount) FROM transaction WHERE installment_group_uuid=?::uuid", BigDecimal.class, group));
        for (var m : java.util.List.of(month(2028, "JANUARY"), month(2028, "FEBRUARY"))) {
            assertEquals(2, m.get("transactions").size());
            for (var tx : m.get("transactions")) {
                if (tx.get("installmentGroupUuid").isNull()) continue;
                assertEquals(group, tx.get("installmentGroupUuid").asText());
                assertEquals("UNPAID", tx.get("status").asText());
                assertEquals(100, tx.get("amount").asInt());
                assertNotEquals(first.get("uuid"), tx.get("uuid"));
                if (tx.get("installmentNumber").asInt() == 3) assertEquals("2028-02-29", tx.get("date").asText());
            }
        }
        assertEquals(1, month(2028, "MARCH").get("transactions").size());
        assertEquals(3, send(get("/api/wallet-year").param("walletUuid", wallet.get("uuid").asText()), null).size());

        body.put("amount", new BigDecimal("0.02"));
        mvc.perform(post("/api/transaction").header("Authorization", owner).contentType("application/json")
                .content(json.writeValueAsString(body))).andExpect(status().isBadRequest());
        assertEquals(3, jdbc.queryForObject("SELECT count(*) FROM transaction WHERE installment_group_uuid=?::uuid", Integer.class, group));
    }

    @Test
    void createYear_WhenRecurringGenerationFails_ShouldRollBackYearMonthsAndOccurrences() throws Exception {
        String cardUuid = send(post("/api/credit-card"), Map.of("name", "Limited card", "bank", "NUBANK",
                "paymentDay", 10, "creditLimit", 600, "wallet", Map.of("uuid", wallet.get("uuid").asText())))
                .get("uuid").asText();
        // Start in December so the initial projection contains thirteen recurring purchases.
        when(calendar.currentMonth()).thenReturn(YearMonth.of(2026, 12));
        when(calendar.today()).thenReturn(YearMonth.of(2026, 12).atDay(1));
        var rule = new HashMap<String, Object>();
        rule.put("wallet", Map.of("uuid", wallet.get("uuid").asText()));
        rule.put("description", "Subscription");
        rule.put("amount", 40);
        rule.put("category", "NON_NEGOTIABLE_LUXURY");
        rule.put("dayOfMonth", 5);
        rule.put("bank", "NUBANK");
        rule.put("paymentMethod", "CARD");
        rule.put("transactionType", "CREDIT");
        rule.put("responsiblePerson", "Ana");
        rule.put("creditCardUuid", cardUuid);
        String recurringUuid = send(post("/api/recurring-transaction"), rule).get("uuid").asText();
        mvc.perform(post("/api/wallet-year").header("Authorization", owner).contentType("application/json")
                .content(json.writeValueAsString(year(2028)))).andExpect(status().isBadRequest());
        var graph = send(get("/api/wallet/{uuid}", wallet.get("uuid").asText()), null);
        assertEquals(2, graph.get("years").size());
        assertEquals(24, graph.get("months").size());
        assertEquals(13, jdbc.queryForObject("SELECT count(*) FROM recurring_occurrence o JOIN recurring_transaction r "
                + "ON r.id=o.recurring_transaction_id WHERE r.uuid=?::uuid", Integer.class, recurringUuid));
    }

    @Test
    void createYear_WhenConcurrent_ShouldCreateOneYearAndTwelveUniqueMonths() throws Exception {
        var gate = new java.util.concurrent.CountDownLatch(1);
        var executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            java.util.concurrent.Callable<Integer> create = () -> {
                gate.await();
                return mvc.perform(post("/api/wallet-year").header("Authorization", owner).contentType("application/json")
                        .content(json.writeValueAsString(year(2028)))).andReturn().getResponse().getStatus();
            };
            var first = executor.submit(create);
            var second = executor.submit(create);
            gate.countDown();
            assertEquals(java.util.Set.of(200, 409), java.util.Set.of(first.get(20, java.util.concurrent.TimeUnit.SECONDS),
                    second.get(20, java.util.concurrent.TimeUnit.SECONDS)));
            assertEquals(12, jdbc.queryForObject("SELECT count(*) FROM month m JOIN wallet w ON w.id=m.wallet_id "
                    + "WHERE w.uuid=?::uuid AND m.year=2028", Integer.class, wallet.get("uuid").asText()));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void walletYearEndpoints_ShouldRequireOwnerAndValidateInput() throws Exception {
        String yearUuid = wallet.get("years").get(0).get("uuid").asText();
        String other = token();
        mvc.perform(get("/api/wallet-year/{uuid}", yearUuid)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/wallet-year/{uuid}", yearUuid).header("Authorization", other)).andExpect(status().isNotFound());
        mvc.perform(get("/api/wallet-year").param("walletUuid", wallet.get("uuid").asText())
                .header("Authorization", other)).andExpect(status().isNotFound());
        mvc.perform(post("/api/wallet-year").header("Authorization", other).contentType("application/json")
                .content(json.writeValueAsString(year(2028)))).andExpect(status().isNotFound());
        for (String uuid : new String[]{"invalid", UUID.randomUUID().toString()}) {
            mvc.perform(get("/api/wallet-year/{uuid}", uuid).header("Authorization", owner))
                    .andExpect(status().is(uuid.equals("invalid") ? 400 : 404));
        }
        mvc.perform(post("/api/wallet-year").header("Authorization", owner).contentType("application/json")
                .content(json.writeValueAsString(year(0)))).andExpect(status().isBadRequest());
    }
}
