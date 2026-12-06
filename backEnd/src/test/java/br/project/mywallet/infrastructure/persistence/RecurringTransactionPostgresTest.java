package br.project.mywallet.infrastructure.persistence;

import br.project.mywallet.application.auth.AccessTokenIssuer;
import br.project.mywallet.application.month.query.FinancialCalendar;
import br.project.mywallet.application.recurringtransaction.usecase.RecurringTransactionSynchronizer;
import br.project.mywallet.application.user.usecase.UserUseCase;
import br.project.mywallet.domain.model.RecurringTransaction;
import br.project.mywallet.support.SecurityIntegrationSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=${MYWALLET_TEST_DATABASE_URL}",
        "spring.datasource.username=${MYWALLET_TEST_DATABASE_USER:postgres}",
        "spring.datasource.password=${MYWALLET_TEST_DATABASE_PASSWORD:}",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true",
        "spring.jpa.open-in-view=false"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "MYWALLET_TEST_DATABASE_URL", matches = ".+")
class RecurringTransactionPostgresTest extends SecurityIntegrationSupport {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired UserUseCase users;
    @Autowired AccessTokenIssuer issuer;
    @MockitoBean FinancialCalendar calendar;
    @MockitoSpyBean RecurringTransactionSynchronizer synchronizer;
    @Autowired br.project.mywallet.application.walletyear.usecase.WalletProjectionProcessor projections;
    String owner;
    String other;
    String walletUuid;
    String currentMonthUuid;

    @BeforeEach
    void setUp() throws Exception {
        when(calendar.currentMonth()).thenReturn(YearMonth.of(2026, 12));
        when(calendar.today()).thenReturn(YearMonth.of(2026, 12).atDay(1));
        owner = token();
        other = token();
        var wallet = send(post("/api/wallet"), Map.of("name", "Recurring tests"));
        walletUuid = wallet.get("uuid").asText();
        currentMonthUuid = wallet.get("years").get(0).get("months").get(11).get("uuid").asText();
    }

    private JsonNode findOrCreateMonth(String walletUuid, String name, int year) throws Exception {
        String normalized = br.project.mywallet.domain.model.Month.normalizeName(name);
        var wallet = send(get("/api/wallet/{uuid}", walletUuid), null);
        for (JsonNode month : wallet.get("months")) {
            if (month.get("name").asText().equals(normalized) && month.get("year").asInt() == year) return month;
        }
        return send(post("/api/month"), Map.of("name", name, "year", year, "wallet", Map.of("uuid", walletUuid)));
    }

    private String token() {
        var user = users.create(registration(UUID.randomUUID() + "@example.com"));
        return "Bearer " + issuer.issue(user.getUuid()).accessToken();
    }

    private JsonNode send(MockHttpServletRequestBuilder request, Object body) throws Exception {
        request.header("Authorization", owner);
        if (body != null) request.contentType("application/json").content(json.writeValueAsString(body));
        var response = mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse();
        var node = json.readTree(response.getContentAsString());
        assertNoInternalIds(node);
        return node;
    }

    private Map<String, Object> rule() {
        var body = new HashMap<String, Object>();
        body.put("wallet", Map.of("uuid", walletUuid));
        body.put("description", "Streaming");
        body.put("amount", new BigDecimal("40.00"));
        body.put("category", "NON_NEGOTIABLE_LUXURY");
        body.put("dayOfMonth", 31);
        body.put("bank", "NUBANK");
        body.put("paymentMethod", "CARD");
        body.put("transactionType", "DEBIT");
        body.put("responsiblePerson", "Ana");
        return body;
    }

    private String month(String name, int year) throws Exception {
        return findOrCreateMonth(walletUuid, name, year).get("uuid").asText();
    }

    private JsonNode transactions(String monthUuid) throws Exception {
        return send(get("/api/month/{uuid}", monthUuid), null).get("transactions");
    }

    private void deleteOwn(String path, String uuid) throws Exception {
        mvc.perform(delete(path + "/{uuid}", uuid).header("Authorization", owner)).andExpect(status().isNoContent());
    }

    private void assertNoInternalIds(JsonNode node) {
        assertFalse(node.has("id"), node.toString());
        node.forEach(this::assertNoInternalIds);
    }

    private void assertAmount(String expected, JsonNode transaction) {
        assertEquals(0, new BigDecimal(expected).compareTo(transaction.get("amount").decimalValue()));
    }

    @Test
    void create_ShouldGenerateFromRegistrationThroughLastCreatedMonthAndKeepStartAfterCalendarChanges() throws Exception {
        send(post("/api/wallet-year"), Map.of("year", 2029, "wallet", Map.of("uuid", walletUuid)));
        send(post("/api/wallet-year"), Map.of("year", 2028, "wallet", Map.of("uuid", walletUuid)));
        var body = rule();
        body.put("startMonth", "1999-01");

        var created = send(post("/api/recurring-transaction"), body);

        assertEquals("2026-12", created.get("startMonth").asText());
        var wallet = send(get("/api/wallet/" + walletUuid), null);
        assertEquals(4, wallet.get("years").size());
        for (var month : wallet.get("months")) {
            boolean eligible = month.get("year").asInt() > 2026 || month.get("name").asText().equals("DECEMBER");
            assertEquals(eligible ? 1 : 0, month.get("transactions").size());
        }
        assertEquals(37, jdbc.queryForObject("SELECT count(*) FROM recurring_occurrence o JOIN recurring_transaction r "
                + "ON r.id=o.recurring_transaction_id WHERE r.uuid=?::uuid", Integer.class, created.get("uuid").asText()));
        String firstUuid = transactions(currentMonthUuid).get(0).get("uuid").asText();
        String januaryUuid = transactions(month("JANUARY", 2027)).get(0).get("uuid").asText();
        deleteOwn("/api/transaction", januaryUuid);
        when(calendar.currentMonth()).thenReturn(YearMonth.of(2027, 3));
        when(calendar.today()).thenReturn(YearMonth.of(2027, 3).atDay(1));
        projections.populateRecurring(UUID.fromString(walletUuid));
        projections.populateRecurring(UUID.fromString(walletUuid));
        assertTrue(transactions(month("JANUARY", 2027)).isEmpty());
        assertTrue(transactions(month("NOVEMBER", 2026)).isEmpty());
        assertEquals(firstUuid, transactions(currentMonthUuid).get(0).get("uuid").asText());
        body.put("amount", 60);
        body.put("startMonth", "2030-01");
        var updated = send(put("/api/recurring-transaction/" + created.get("uuid").asText()), body);
        assertEquals("2026-12", updated.get("startMonth").asText());
        assertAmount("40", transactions(currentMonthUuid).get(0));
        assertAmount("60", transactions(month("DECEMBER", 2029)).get(0));
    }

    @Test
    void create_WhenRegistrationMonthWasDeleted_ShouldRestoreItForNonCardRecurringExpense() throws Exception {
        deleteOwn("/api/month", currentMonthUuid);
        var body = rule();
        body.put("category", "FIXED_EXPENSE");
        body.put("paymentMethod", "PIX");
        var created = send(post("/api/recurring-transaction"), body);
        String restored = month("DECEMBER", 2026);
        assertNotEquals(currentMonthUuid, restored);
        assertEquals(1, transactions(restored).size());
        assertEquals(created.get("uuid"), transactions(restored).get(0).get("recurringTransactionUuid"));
        assertTrue(transactions(month("NOVEMBER", 2026)).isEmpty());
        assertEquals(13, jdbc.queryForObject("SELECT count(*) FROM recurring_occurrence o JOIN recurring_transaction r "
                + "ON r.id=o.recurring_transaction_id WHERE r.uuid=?::uuid", Integer.class, created.get("uuid").asText()));
    }

    @Test
    void cloneRecurringTransactions_ShouldGenerateIndependentOccurrencesOnlyInEligibleTargetMonths() throws Exception {
        String sourceUuid = send(post("/api/recurring-transaction"), rule()).get("uuid").asText();
        var sourceTransaction = transactions(currentMonthUuid).get(0).deepCopy();
        ((com.fasterxml.jackson.databind.node.ObjectNode) sourceTransaction).put("status", "PAID");
        send(put("/api/transaction/{uuid}", sourceTransaction.get("uuid").asText()), sourceTransaction);
        var target = send(post("/api/wallet"), Map.of("name", "Clone destination"));
        String targetWallet = target.get("uuid").asText();
        String targetMonth = target.get("years").get(0).get("months").get(11).get("uuid").asText();
        String february = findOrCreateMonth(targetWallet, "FEBRUARY", 2027).get("uuid").asText();
        String past = findOrCreateMonth(targetWallet, "NOVEMBER", 2026).get("uuid").asText();

        var copies = send(post("/api/recurring-transaction/clone"), Map.of(
                "recurringTransactionUuids", List.of(sourceUuid), "targetWalletUuid", targetWallet));
        String copyUuid = copies.get(0).get("uuid").asText();

        assertNotEquals(sourceUuid, copyUuid);
        assertEquals(targetWallet, copies.get(0).get("wallet").get("uuid").asText());
        assertTrue(copies.get(0).get("creditCardUuid").isNull());
        for (String month : List.of(targetMonth, february)) {
            var generated = transactions(month);
            assertEquals(1, generated.size());
            assertEquals(copyUuid, generated.get(0).get("recurringTransactionUuid").asText());
            assertEquals("UNPAID", generated.get(0).get("status").asText());
            assertNotEquals(sourceTransaction.get("uuid").asText(), generated.get(0).get("uuid").asText());
        }
        assertEquals("2027-02-28", transactions(february).get(0).get("date").asText());
        assertTrue(transactions(past).isEmpty());
        assertEquals("PAID", transactions(currentMonthUuid).get(0).get("status").asText());
        assertEquals(sourceUuid, transactions(currentMonthUuid).get(0).get("recurringTransactionUuid").asText());
        var future = findOrCreateMonth(targetWallet, "MARCH", 2027);
        assertEquals(copyUuid, future.get("transactions").get(0).get("recurringTransactionUuid").asText());
        deleteOwn("/api/recurring-transaction", copyUuid);
        assertTrue(transactions(targetMonth).isEmpty());
        assertEquals(sourceUuid, send(get("/api/recurring-transaction/{uuid}", sourceUuid), null).get("uuid").asText());
    }

    @Test
    void cloneRecurringTransactions_WhenSelectionOrOwnershipIsInvalid_ShouldNotCreateCopies() throws Exception {
        String sourceUuid = send(post("/api/recurring-transaction"), rule()).get("uuid").asText();
        var target = send(post("/api/wallet"), Map.of("name", "Clone destination"));
        String targetWallet = target.get("uuid").asText();
        String targetMonth = target.get("years").get(0).get("months").get(11).get("uuid").asText();
        var valid = Map.of("recurringTransactionUuids", List.of(sourceUuid), "targetWalletUuid", targetWallet);
        mvc.perform(post("/api/recurring-transaction/clone").header("Authorization", other)
                .contentType("application/json").content(json.writeValueAsString(valid))).andExpect(status().isNotFound());
        for (String destination : List.of(walletUuid, UUID.randomUUID().toString())) {
            mvc.perform(post("/api/recurring-transaction/clone").header("Authorization", owner).contentType("application/json")
                    .content(json.writeValueAsString(Map.of("recurringTransactionUuids", List.of(sourceUuid),
                            "targetWalletUuid", destination))))
                    .andExpect(destination.equals(walletUuid) ? status().isBadRequest() : status().isNotFound());
        }
        String inactive = send(post("/api/recurring-transaction"), rule()).get("uuid").asText();
        deleteOwn("/api/recurring-transaction", inactive);
        for (String invalid : List.of(inactive, UUID.randomUUID().toString())) {
            mvc.perform(post("/api/recurring-transaction/clone").header("Authorization", owner).contentType("application/json")
                    .content(json.writeValueAsString(Map.of("recurringTransactionUuids", List.of(sourceUuid, invalid),
                            "targetWalletUuid", targetWallet)))).andExpect(status().isNotFound());
        }
        var foreignWallet = json.readTree(mvc.perform(post("/api/wallet").header("Authorization", other)
                .contentType("application/json").content("{\"name\":\"Foreign\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        var foreignRule = rule();
        foreignRule.put("wallet", Map.of("uuid", foreignWallet.get("uuid").asText()));
        String foreignUuid = json.readTree(mvc.perform(post("/api/recurring-transaction").header("Authorization", other)
                .contentType("application/json").content(json.writeValueAsString(foreignRule)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("uuid").asText();
        for (var request : List.of(
                Map.of("recurringTransactionUuids", List.of(sourceUuid, foreignUuid), "targetWalletUuid", targetWallet),
                Map.of("recurringTransactionUuids", List.of(sourceUuid), "targetWalletUuid", foreignWallet.get("uuid").asText()))) {
            mvc.perform(post("/api/recurring-transaction/clone").header("Authorization", owner).contentType("application/json")
                    .content(json.writeValueAsString(request))).andExpect(status().isNotFound());
        }
        assertTrue(send(get("/api/recurring-transaction").param("walletUuid", targetWallet), null).isEmpty());
        assertTrue(transactions(targetMonth).isEmpty());
    }

    @Test
    void cloneRecurringTransactions_WhenGenerationFails_ShouldRollBackAllRulesTransactionsAndOccurrences() throws Exception {
        String first = send(post("/api/recurring-transaction"), rule()).get("uuid").asText();
        String second = send(post("/api/recurring-transaction"), rule()).get("uuid").asText();
        var targetWallet = send(post("/api/wallet"), Map.of("name", "Clone destination"));
        String destination = targetWallet.get("uuid").asText();
        String targetMonth = targetWallet.get("years").get(0).get("months").get(11).get("uuid").asText();
        RecurringTransactionSynchronizer target = org.springframework.test.util.AopTestUtils.getUltimateTargetObject(synchronizer);
        doAnswer(call -> {
            call.callRealMethod();
            throw new IllegalStateException("Simulated failure after clone generation");
        }).when(target).synchronize(any(RecurringTransaction.class));
        mvc.perform(post("/api/recurring-transaction/clone").header("Authorization", owner).contentType("application/json")
                .content(json.writeValueAsString(Map.of("recurringTransactionUuids", List.of(first, second),
                        "targetWalletUuid", destination)))).andExpect(status().isInternalServerError());
        assertTrue(send(get("/api/recurring-transaction").param("walletUuid", destination), null).isEmpty());
        assertTrue(transactions(targetMonth).isEmpty());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM recurring_occurrence o JOIN month m ON m.id=o.month_id "
                + "WHERE m.uuid = ?::uuid", Integer.class, targetMonth));
        assertEquals(2, transactions(currentMonthUuid).size());
    }

    @Test
    void create_ShouldGenerateThreeCategoriesWithCalendarDatesAndReadonlyMetadata() throws Exception {
        String february = month("Fevereiro", 2027);
        var luxury = rule();
        String supplied = UUID.randomUUID().toString();
        luxury.put("uuid", supplied);
        luxury.put("income", true);
        var created = send(post("/api/recurring-transaction"), luxury);
        assertNotEquals(supplied, created.get("uuid").asText());
        assertFalse(created.get("income").asBoolean());
        assertTrue(created.get("wallet").get("months").isNull());
        var cost = rule();
        cost.put("category", "FIXED_EXPENSE");
        cost.put("transactionType", "DEBIT");
        cost.put("paymentMethod", "PIX");
        send(post("/api/recurring-transaction"), cost);
        var income = rule();
        income.put("category", "RECURRING_INCOME");
        income.put("transactionType", "DEBIT");
        income.put("paymentMethod", "PIX");
        income.put("description", "Salary");
        income.put("amount", new BigDecimal("5000.10"));
        send(post("/api/recurring-transaction"), income);
        for (String period : List.of(currentMonthUuid, february, month("Fevereiro", 2028))) {
            var entries = transactions(period);
            assertEquals(3, entries.size());
            Set<String> uuids = new HashSet<>();
            for (var entry : entries) {
                assertTrue(uuids.add(entry.get("uuid").asText()));
                assertEquals("UNPAID", entry.get("status").asText());
                assertEquals(1, entry.get("installments").asInt());
                assertTrue(entry.hasNonNull("recurringTransactionUuid"));
            }
        }
        assertEquals("2027-02-28", transactions(february).get(0).get("date").asText());
        String leap = month("Janeiro", 2028);
        assertEquals("2028-01-31", transactions(leap).get(0).get("date").asText());
        assertTrue(transactions(month("Novembro", 2026)).isEmpty());
        assertEquals(3, send(get("/api/recurring-transaction").param("walletUuid", walletUuid), null).size());
        // Caller-supplied provenance cannot turn a manual transaction into an occurrence.
        var manual = transactions(currentMonthUuid).get(0).deepCopy();
        manual.withObject("/month").put("uuid", currentMonthUuid);
        var result = send(post("/api/transaction"), manual);
        assertTrue(result.get("recurringTransactionUuid").isNull());
        assertTrue(result.get("recurringCategory").isNull());
    }

    @Test
    void synchronize_ShouldUpdatePaidManagedOccurrencesAndPreserveMonthlyOverridesSkipsAndHistory() throws Exception {
        String past = month("NOVEMBER", 2026);
        String january = month("JANUARY", 2027);
        String february = month("FEBRUARY", 2027);
        String march = month("MARCH", 2027);
        String april = month("APRIL", 2027);
        var body = rule();
        String ruleUuid = send(post("/api/recurring-transaction"), body).get("uuid").asText();
        var paid = transactions(january).get(0).deepCopy();
        paid.withObject("").put("status", "PAID");
        send(put("/api/transaction/{uuid}", paid.get("uuid").asText()), paid);
        var override = transactions(february).get(0).deepCopy();
        override.withObject("").put("amount", 45);
        send(put("/api/transaction/{uuid}", override.get("uuid").asText()), override);
        deleteOwn("/api/transaction", transactions(march).get(0).get("uuid").asText());
        var historical = paid.deepCopy();
        historical.withObject("/month").put("uuid", past);
        historical.withObject("").put("date", "2026-11-15");
        String historicalUuid = send(post("/api/transaction"), historical).get("uuid").asText();
        body.put("amount", 60);
        body.put("category", "FIXED_EXPENSE");
        body.put("transactionType", "DEBIT");
        var updated = send(put("/api/recurring-transaction/{uuid}", ruleUuid), body);
        assertEquals(ruleUuid, updated.get("uuid").asText());
        assertAmount("60", transactions(currentMonthUuid).get(0));
        assertAmount("60", transactions(april).get(0));
        assertEquals("FIXED_EXPENSE", transactions(april).get(0).get("recurringCategory").asText());
        assertAmount("60", transactions(january).get(0));
        assertEquals("PAID", transactions(january).get(0).get("status").asText());
        assertEquals("FIXED_EXPENSE", transactions(january).get(0).get("recurringCategory").asText());
        assertAmount("45", transactions(february).get(0));
        send(put("/api/month/{uuid}", march), Map.of("name", "Março", "year", 2027,
                "wallet", Map.of("uuid", walletUuid)));
        assertTrue(transactions(march).isEmpty());
        mvc.perform(put("/api/month/{uuid}", march).header("Authorization", owner).contentType("application/json")
                .content(json.writeValueAsString(Map.of("name", "MAY", "year", 2027, "wallet", Map.of("uuid", walletUuid)))))
                .andExpect(status().isConflict());
        deleteOwn("/api/recurring-transaction", ruleUuid);
        assertTrue(transactions(currentMonthUuid).isEmpty());
        assertTrue(transactions(april).isEmpty());
        assertEquals(1, transactions(january).size());
        assertEquals(ruleUuid, transactions(january).get(0).get("recurringTransactionUuid").asText());
        assertAmount("45", transactions(february).get(0));
        assertEquals(historicalUuid, transactions(past).get(0).get("uuid").asText());
        assertTrue(transactions(month("MAY", 2027)).isEmpty());
        mvc.perform(get("/api/recurring-transaction/{uuid}", ruleUuid).header("Authorization", owner))
                .andExpect(status().isNotFound());
        assertTrue(send(get("/api/recurring-transaction").param("walletUuid", walletUuid), null).isEmpty());
    }

    @Test
    void endpoints_ShouldEnforceOwnershipValidationAndImmutableWallet() throws Exception {
        var body = rule();
        var created = send(post("/api/recurring-transaction"), body);
        String uuid = created.get("uuid").asText();
        for (var request : List.of(get("/api/recurring-transaction/{uuid}", uuid),
                put("/api/recurring-transaction/{uuid}", uuid).contentType("application/json").content("{}"),
                delete("/api/recurring-transaction/{uuid}", uuid),
                get("/api/recurring-transaction").param("walletUuid", walletUuid),
                post("/api/recurring-transaction").contentType("application/json").content(json.writeValueAsString(body)))) {
            mvc.perform(request.header("Authorization", other)).andExpect(status().isNotFound());
        }
        mvc.perform(get("/api/recurring-transaction").param("walletUuid", walletUuid)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/recurring-transaction").header("Authorization", owner)).andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"));
        mvc.perform(get("/api/recurring-transaction/not-a-uuid").header("Authorization", owner)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/recurring-transaction/{uuid}", UUID.randomUUID()).header("Authorization", owner))
                .andExpect(status().isNotFound());
        for (var invalid : List.of(Map.of("dayOfMonth", 0), Map.of("amount", -1), Map.of("amount", 1.001),
                Map.of("category", "FIXED_EXPENSE", "transactionType", "CREDIT"), Map.of("paymentMethod", "INVALID"), Map.of("bank", "INVALID"))) {
            var payload = rule();
            payload.putAll(invalid);
            mvc.perform(post("/api/recurring-transaction").header("Authorization", owner).contentType("application/json")
                    .content(json.writeValueAsString(payload))).andExpect(status().isBadRequest());
        }
        var newWallet = send(post("/api/wallet"), Map.of("name", "Other own wallet"));
        body.put("wallet", Map.of("uuid", newWallet.get("uuid").asText()));
        mvc.perform(put("/api/recurring-transaction/{uuid}", uuid).header("Authorization", owner).contentType("application/json")
                .content(json.writeValueAsString(body))).andExpect(status().isBadRequest());
        assertEquals(1, transactions(currentMonthUuid).size());
    }

    @Test
    void synchronize_WhenCalendarAdvances_ShouldPreservePreviousPendingMonth() throws Exception {
        var body = rule();
        String ruleUuid = send(post("/api/recurring-transaction"), body).get("uuid").asText();
        String originalTransactionUuid = transactions(currentMonthUuid).get(0).get("uuid").asText();
        String january = month("JANUARY", 2027);
        when(calendar.currentMonth()).thenReturn(YearMonth.of(2027, 1));
        when(calendar.today()).thenReturn(YearMonth.of(2027, 1).atDay(1));
        body.put("amount", 60);
        send(put("/api/recurring-transaction/{uuid}", ruleUuid), body);
        assertAmount("40", transactions(currentMonthUuid).get(0));
        assertAmount("60", transactions(january).get(0));
        deleteOwn("/api/recurring-transaction", ruleUuid);
        assertTrue(transactions(january).isEmpty());
        var previous = transactions(currentMonthUuid).get(0);
        assertEquals(originalTransactionUuid, previous.get("uuid").asText());
        assertEquals("UNPAID", previous.get("status").asText());
        assertEquals(ruleUuid, previous.get("recurringTransactionUuid").asText());
    }

    @Test
    void deleteMonthAndWallet_ShouldCascadeWithoutDeletingRulesWithMonth() throws Exception {
        String ruleUuid = send(post("/api/recurring-transaction"), rule()).get("uuid").asText();
        deleteOwn("/api/month", currentMonthUuid);
        send(get("/api/recurring-transaction/{uuid}", ruleUuid), null);
        String recreated = month("DECEMBER", 2026);
        assertEquals(1, transactions(recreated).size());
        deleteOwn("/api/wallet", walletUuid);
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM recurring_transaction WHERE uuid = ?::uuid", Integer.class, ruleUuid));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM month WHERE uuid = ?::uuid", Integer.class, recreated));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM recurring_occurrence o LEFT JOIN transaction t ON t.id=o.transaction_id "
                + "WHERE o.state <> 'SKIPPED' AND t.id IS NULL", Integer.class));
    }

    @Test
    void create_WhenGenerationFails_ShouldRollBackRuleTransactionsAndOccurrences() throws Exception {
        RecurringTransactionSynchronizer target = org.springframework.test.util.AopTestUtils.getUltimateTargetObject(synchronizer);
        doAnswer(call -> {
            call.callRealMethod();
            throw new IllegalStateException("Simulated failure after generation");
        }).when(target).synchronize(any(RecurringTransaction.class));
        mvc.perform(post("/api/recurring-transaction").header("Authorization", owner).contentType("application/json")
                .content(json.writeValueAsString(rule()))).andExpect(status().isInternalServerError());
        assertTrue(send(get("/api/recurring-transaction").param("walletUuid", walletUuid), null).isEmpty());
        assertTrue(transactions(currentMonthUuid).isEmpty());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM recurring_occurrence o JOIN month m ON m.id=o.month_id "
                + "WHERE m.uuid = ?::uuid", Integer.class, currentMonthUuid));
    }

    @Test
    void concurrentMonthCreationAndRuleUpdate_ShouldProduceOneUpdatedOccurrence() throws Exception {
        String ruleUuid = send(post("/api/recurring-transaction"), rule()).get("uuid").asText();
        var body = rule();
        body.put("amount", 80);
        var gate = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var creation = executor.submit(() -> { gate.await(); return month("JANUARY", 2029); });
            var update = executor.submit(() -> { gate.await(); return send(put("/api/recurring-transaction/{uuid}", ruleUuid), body); });
            gate.countDown();
            String january = creation.get(20, TimeUnit.SECONDS);
            update.get(20, TimeUnit.SECONDS);
            assertEquals(1, transactions(january).size());
            assertAmount("80", transactions(january).get(0));
            assertAmount("80", transactions(currentMonthUuid).get(0));
            assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM recurring_occurrence o JOIN month m ON m.id=o.month_id "
                    + "WHERE m.uuid = ?::uuid", Integer.class, january));
        } finally { executor.shutdownNow(); }
    }

    @Test
    void concurrentMonthCreation_ShouldReturnConflictInsteadOfDuplicatingPeriod() throws Exception {
        send(post("/api/recurring-transaction"), rule());
        var gate = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> create = () -> {
                gate.await();
                return mvc.perform(post("/api/month").header("Authorization", owner).contentType("application/json")
                        .content(json.writeValueAsString(Map.of("name", "JANUARY", "year", 2029,
                                "wallet", Map.of("uuid", walletUuid))))).andReturn().getResponse().getStatus();
            };
            var a = executor.submit(create);
            var b = executor.submit(create);
            gate.countDown();
            assertEquals(Set.of(200, 409), Set.of(a.get(20, TimeUnit.SECONDS), b.get(20, TimeUnit.SECONDS)));
        } finally { executor.shutdownNow(); }
    }

    @Test
    void concurrentMonthlyDeletionAndRuleUpdate_ShouldKeepSkippedOccurrence() throws Exception {
        String ruleUuid = send(post("/api/recurring-transaction"), rule()).get("uuid").asText();
        String transactionUuid = transactions(currentMonthUuid).get(0).get("uuid").asText();
        var body = rule();
        body.put("amount", 80);
        var gate = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var deletion = executor.submit(() -> { gate.await(); deleteOwn("/api/transaction", transactionUuid); return true; });
            var update = executor.submit(() -> { gate.await(); return send(put("/api/recurring-transaction/{uuid}", ruleUuid), body); });
            gate.countDown();
            deletion.get(20, TimeUnit.SECONDS);
            update.get(20, TimeUnit.SECONDS);
            assertTrue(transactions(currentMonthUuid).isEmpty());
            assertEquals("SKIPPED", jdbc.queryForObject("SELECT o.state FROM recurring_occurrence o JOIN month m ON m.id=o.month_id "
                    + "WHERE m.uuid = ?::uuid", String.class, currentMonthUuid));
        } finally { executor.shutdownNow(); }
    }
}
