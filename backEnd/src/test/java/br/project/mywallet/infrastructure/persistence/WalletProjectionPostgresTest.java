package br.project.mywallet.infrastructure.persistence;

import br.project.mywallet.application.auth.AccessTokenIssuer;
import br.project.mywallet.application.month.query.FinancialCalendar;
import br.project.mywallet.application.user.usecase.UserUseCase;
import br.project.mywallet.application.walletyear.usecase.WalletProjectionProcessor;
import br.project.mywallet.support.SecurityIntegrationSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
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
class WalletProjectionPostgresTest extends SecurityIntegrationSupport {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired UserUseCase users;
    @Autowired AccessTokenIssuer issuer;
    @Autowired WalletProjectionProcessor processor;
    @MockitoBean FinancialCalendar calendar;
    String owner;
    UUID wallet;

    @BeforeEach
    void setUp() throws Exception {
        currentMonth(2026, 12);
        owner = "Bearer " + issuer.issue(users.create(registration(UUID.randomUUID() + "@example.com")).getUuid()).accessToken();
        wallet = UUID.fromString(send(post("/api/wallet"), Map.of("name", "Legacy projection")).get("uuid").asText());
    }

    private void currentMonth(int year, int month) {
        when(calendar.currentMonth()).thenReturn(YearMonth.of(year, month));
        when(calendar.today()).thenReturn(YearMonth.of(year, month).atDay(1));
    }

    private JsonNode send(MockHttpServletRequestBuilder request, Object body) throws Exception {
        request.header("Authorization", owner);
        if (body != null) request.contentType("application/json").content(json.writeValueAsString(body));
        return json.readTree(mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private String month(int year, String name) throws Exception {
        for (var month : send(get("/api/wallet/" + wallet), null).get("months")) {
            if (month.get("year").asInt() == year && month.get("name").asText().equals(name)) return month.get("uuid").asText();
        }
        throw new AssertionError("Month not found: " + year + " " + name);
    }

    private String legacyTransaction(int year, String name, String date, int number, String status) throws Exception {
        var body = new HashMap<String, Object>();
        body.put("date", date);
        body.put("description", "Legacy furniture");
        body.put("amount", 300);
        body.put("installments", 1);
        body.put("income", false);
        body.put("bank", "NUBANK");
        body.put("paymentMethod", "PIX");
        body.put("transactionType", "DEBIT");
        body.put("status", status);
        body.put("responsiblePerson", "Ana");
        body.put("month", Map.of("uuid", month(year, name)));
        String uuid = send(post("/api/transaction"), body).get("uuid").asText();
        jdbc.update("UPDATE transaction SET installments=3, installment_number=?, installment_schedule_completed=false WHERE uuid=?::uuid", number, uuid);
        return uuid;
    }

    private int countGroup(String group) {
        return jdbc.queryForObject("SELECT count(*) FROM transaction WHERE installment_group_uuid=?::uuid", Integer.class, group);
    }

    @Test
    void propagateLegacy_ShouldReuseManualCopiesPreservePaidValuesAndNeverRecreateLaterDeletions() throws Exception {
        String first = legacyTransaction(2026, "DECEMBER", "2026-12-31", 1, "PAID");
        // Old manual copies used the default number 1 and can have a different day/payment state.
        String second = legacyTransaction(2027, "JANUARY", "2027-01-15", 1, "PAID");
        processor.propagateInstallments(wallet);
        processor.propagateInstallments(wallet);

        var original = send(get("/api/transaction/" + first), null);
        String group = original.get("installmentGroupUuid").asText();
        assertEquals(3, countGroup(group));
        assertEquals(300, original.get("amount").asInt());
        assertEquals("PAID", original.get("status").asText());
        var reused = send(get("/api/transaction/" + second), null);
        assertEquals(group, reused.get("installmentGroupUuid").asText());
        assertEquals(2, reused.get("installmentNumber").asInt());
        assertEquals("2027-01-15", reused.get("date").asText());
        assertEquals("PAID", reused.get("status").asText());
        var last = send(get("/api/month/" + month(2027, "FEBRUARY")), null).get("transactions").get(0);
        assertEquals("2027-02-28", last.get("date").asText());
        assertEquals(300, last.get("amount").asInt());
        assertEquals(3, last.get("installmentNumber").asInt());
        assertEquals("UNPAID", last.get("status").asText());
        assertFalse(last.has("installmentScheduleCompleted"));
        assertEquals(3, jdbc.queryForObject("SELECT count(*) FROM transaction WHERE installment_group_uuid=?::uuid "
                + "AND installment_schedule_completed=true", Integer.class, group));
        assertTrue(send(get("/api/month/" + month(2027, "MARCH")), null).get("transactions").isEmpty());

        mvc.perform(delete("/api/transaction/" + last.get("uuid").asText()).header("Authorization", owner)).andExpect(status().isNoContent());
        processor.propagateInstallments(wallet);
        assertEquals(2, countGroup(group));
    }

    @Test
    void propagateLegacy_WhenGroupHasHole_ShouldFillOnlyMissingNumberAndKeepExistingIdentityAndOverrides() throws Exception {
        String first = legacyTransaction(2026, "DECEMBER", "2026-12-31", 1, "PAID");
        String last = legacyTransaction(2027, "FEBRUARY", "2027-02-28", 3, "PAID");
        String group = UUID.randomUUID().toString();
        jdbc.update("UPDATE transaction SET installment_group_uuid=?::uuid WHERE uuid IN (?::uuid, ?::uuid)", group, first, last);
        jdbc.update("UPDATE transaction SET amount=250 WHERE uuid=?::uuid", last);

        processor.propagateInstallments(wallet);
        processor.propagateInstallments(wallet);

        assertEquals(3, countGroup(group));
        var preserved = send(get("/api/transaction/" + last), null);
        assertEquals(250, preserved.get("amount").asInt());
        assertEquals("PAID", preserved.get("status").asText());
        assertEquals(1, send(get("/api/month/" + month(2027, "JANUARY")), null).get("transactions").size());
    }

    @Test
    void propagateLegacy_WhenMissingYear_ShouldCreateAllMonthsAndRecurringWithoutSplittingLegacyAmount() throws Exception {
        send(post("/api/recurring-transaction"), Map.of("wallet", Map.of("uuid", wallet), "description", "Rent", "amount", 40,
                "category", "FIXED_EXPENSE", "dayOfMonth", 31, "bank", "NUBANK", "paymentMethod", "PIX",
                "transactionType", "DEBIT", "responsiblePerson", "Ana"));
        String first = legacyTransaction(2027, "DECEMBER", "2027-12-31", 1, "UNPAID");
        processor.propagateInstallments(wallet);
        String group = send(get("/api/transaction/" + first), null).get("installmentGroupUuid").asText();
        assertEquals(3, countGroup(group));
        assertEquals(new BigDecimal("900.00"), jdbc.queryForObject(
                "SELECT sum(amount) FROM transaction WHERE installment_group_uuid=?::uuid", BigDecimal.class, group));
        assertEquals(2, send(get("/api/month/" + month(2028, "FEBRUARY")), null).get("transactions").size());
        assertEquals(1, send(get("/api/month/" + month(2028, "MARCH")), null).get("transactions").size());
        assertEquals(12, jdbc.queryForObject("SELECT count(*) FROM month WHERE wallet_id=(SELECT id FROM wallet WHERE uuid=?::uuid) AND year=2028",
                Integer.class, wallet.toString()));
    }

    @Test
    void ensureProjection_WhenDecemberAndYearChanges_ShouldRepairOldWalletWithoutExtraYearOrDuplicates() throws Exception {
        jdbc.update("DELETE FROM month WHERE wallet_id=(SELECT id FROM wallet WHERE uuid=?::uuid) AND year=2027", wallet.toString());
        jdbc.update("DELETE FROM wallet_year WHERE wallet_id=(SELECT id FROM wallet WHERE uuid=?::uuid) AND year=2027", wallet.toString());
        processor.ensureProjection(wallet);
        processor.ensureProjection(wallet);
        assertEquals(2, send(get("/api/wallet/" + wallet), null).get("years").size());
        assertEquals(12, jdbc.queryForObject("SELECT count(*) FROM month WHERE wallet_id=(SELECT id FROM wallet WHERE uuid=?::uuid) AND year=2027",
                Integer.class, wallet.toString()));
        currentMonth(2027, 1);
        processor.ensureProjection(wallet);
        currentMonth(2027, 12);
        processor.ensureProjection(wallet);
        var graph = send(get("/api/wallet/" + wallet), null);
        assertEquals(3, graph.get("years").size());
        assertEquals(36, graph.get("months").size());
        assertEquals(2028, graph.get("years").get(2).get("year").asInt());
    }

    @Test
    void propagateLegacyCardPurchase_ShouldKeepPerInstallmentAmountAndSynchronizeInvoicesAtomically() throws Exception {
        String card = send(post("/api/credit-card"), Map.of("name", "Legacy card", "bank", "NUBANK",
                "paymentDay", 10, "creditLimit", 1000, "wallet", Map.of("uuid", wallet))).get("uuid").asText();
        String first = legacyTransaction(2026, "DECEMBER", "2026-12-31", 1, "PAID");
        jdbc.update("UPDATE transaction SET credit_card_id=(SELECT id FROM credit_card WHERE uuid=?::uuid), "
                + "payment_method='CARD', transaction_type='CREDIT' WHERE uuid=?::uuid", card, first);

        processor.propagateInstallments(wallet);
        processor.propagateInstallments(wallet);

        String group = send(get("/api/transaction/" + first), null).get("installmentGroupUuid").asText();
        assertEquals(3, countGroup(group));
        assertEquals(new BigDecimal("900.00"), jdbc.queryForObject(
                "SELECT sum(amount) FROM transaction WHERE installment_group_uuid=?::uuid", BigDecimal.class, group));
        assertEquals(3, jdbc.queryForObject("SELECT count(*) FROM transaction WHERE installment_group_uuid=?::uuid "
                + "AND status='PAID' AND credit_card_invoice_id IS NOT NULL", Integer.class, group));
        assertEquals(3, jdbc.queryForObject("SELECT count(DISTINCT credit_card_invoice_id) FROM transaction "
                + "WHERE installment_group_uuid=?::uuid", Integer.class, group));
        assertEquals(100, send(get("/api/credit-card/" + card), null).get("availableLimit").asInt());
    }

    @Test
    void ensureProjection_WhenRecurringCreditFails_ShouldKeepNextYearCommitted() throws Exception {
        String card = send(post("/api/credit-card"), Map.of("name", "Limited card", "bank", "NUBANK",
                "paymentDay", 10, "creditLimit", 600, "wallet", Map.of("uuid", wallet))).get("uuid").asText();
        var rule = new HashMap<String, Object>();
        rule.put("wallet", Map.of("uuid", wallet));
        rule.put("description", "Subscription");
        rule.put("amount", 40);
        rule.put("category", "NON_NEGOTIABLE_LUXURY");
        rule.put("dayOfMonth", 5);
        rule.put("bank", "NUBANK");
        rule.put("paymentMethod", "CARD");
        rule.put("transactionType", "CREDIT");
        rule.put("responsiblePerson", "Ana");
        rule.put("creditCardUuid", card);
        send(post("/api/recurring-transaction"), rule);
        currentMonth(2027, 1);

        processor.ensureProjection(wallet);
        assertThrows(IllegalArgumentException.class, () -> processor.populateRecurring(wallet));

        var graph = send(get("/api/wallet/" + wallet), null);
        assertEquals(3, graph.get("years").size());
        assertEquals(36, graph.get("months").size());
        assertEquals(2028, graph.get("years").get(2).get("year").asInt());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM transaction t JOIN month m ON m.id=t.month_id "
                + "JOIN wallet w ON w.id=m.wallet_id WHERE w.uuid=?::uuid AND m.year=2028", Integer.class, wallet.toString()));
    }

    @Test
    void propagateLegacy_WhenConcurrent_ShouldCreateOneGroupAndOneRecordPerInstallment() throws Exception {
        String first = legacyTransaction(2027, "DECEMBER", "2027-12-31", 1, "UNPAID");
        var gate = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            java.util.concurrent.Callable<Void> repair = () -> {
                gate.await();
                processor.propagateInstallments(wallet);
                return null;
            };
            var one = executor.submit(repair);
            var two = executor.submit(repair);
            gate.countDown();
            one.get(20, TimeUnit.SECONDS);
            two.get(20, TimeUnit.SECONDS);
        } finally { executor.shutdownNow(); }
        String group = send(get("/api/transaction/" + first), null).get("installmentGroupUuid").asText();
        assertEquals(3, countGroup(group));
        assertEquals(3, jdbc.queryForObject("SELECT count(DISTINCT installment_number) FROM transaction WHERE installment_group_uuid=?::uuid",
                Integer.class, group));
    }
}
